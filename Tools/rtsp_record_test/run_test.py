"""Test client ghi hình (controlui/record) với camera giả trên PC.  Chạy:  python Tools/rtsp_record_test/run_test.py

Camera giả: ISAPI GET/PUT + RTSP/TCP đều đòi Digest; luồng có single NAL, STAP-A, FU-A, mất gói, timestamp quay vòng.
"""
import base64, hashlib, os, re, socket, struct, subprocess, sys, tempfile, threading

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(ROOT, "NativePlugins/ControlUiAndroidLib/controlui/src/main/java/com/eduxplore/control/record")
JBR = os.environ.get("JAVA_HOME") or r"C:\Program Files\Android\Android Studio\jbr"
START = b"\0\0\0\1"
md5 = lambda s: hashlib.md5(s.encode()).hexdigest()


def make_sps(width, height):
    bits = []
    u = lambda v, n: bits.extend((v >> (n - 1 - i)) & 1 for i in range(n))
    ue = lambda v: (u(0, (v + 1).bit_length() - 1), u(v + 1, (v + 1).bit_length()))
    u(100, 8); u(0, 8); u(40, 8); ue(0)          # High profile
    ue(1); ue(0); ue(0); u(0, 1); u(0, 1)
    ue(0); ue(0); ue(0); ue(1); u(0, 1)
    mw, mh = (width + 15) // 16, (height + 15) // 16
    ue(mw - 1); ue(mh - 1); u(1, 1); u(1, 1)
    crop = (mw * 16 - width, mh * 16 - height)
    u(1 if any(crop) else 0, 1)
    if any(crop):
        ue(0); ue(crop[0] // 2); ue(0); ue(crop[1] // 2)
    u(0, 1); u(1, 1)
    while len(bits) % 8:
        u(0, 1)
    raw = bytes(int("".join(map(str, bits[i:i + 8])), 2) for i in range(0, len(bits), 8))
    out, zeros = bytearray([0x67]), 0
    for b in raw:
        if zeros >= 2 and b <= 3:
            out.append(3); zeros = 0
        zeros = zeros + 1 if b == 0 else 0
        out.append(b)
    return bytes(out)


SPS, PPS = make_sps(1920, 1080), bytes([0x68, 0xCE, 0x3C, 0x80])
IDR = bytes([0x65]) + os.urandom(5000)
P1 = bytes([0x41]) + os.urandom(100)
P2A, P2B = bytes([0x41]) + os.urandom(40), bytes([0x41]) + os.urandom(60)
LOST = bytes([0x41]) + os.urandom(50)
IDR2 = bytes([0x65]) + os.urandom(80)


def check_auth(headers, method):
    a = headers.get("authorization", "")
    p = dict(re.findall(r'(\w+)="?([^",]*)"?', a))
    if "response" not in p:
        return False
    ha1, ha2 = md5("admin:cam:secret"), md5(method + ":" + p["uri"])
    return p["response"] == md5(":".join([ha1, p["nonce"], p["nc"], p["cnonce"], "auth", ha2]))


def read_request(f):
    first = f.readline().decode()
    if not first:
        return None
    headers = {}
    while True:
        line = f.readline().decode().strip()
        if not line:
            break
        k, v = line.split(":", 1)
        headers[k.lower()] = v.strip()
    body = f.read(int(headers.get("content-length", 0))).decode()
    method, uri = first.split()[:2]
    return method, uri, headers, body


def reply(conn, proto, status, extra="", body=""):
    conn.sendall(f"{proto} {status} X\r\n{extra}Content-Length: {len(body)}\r\n\r\n{body}".encode())


CHALLENGE = 'WWW-Authenticate: Digest realm="cam", nonce="abc123", qop="auth"\r\n'
config = {"xml": "<StreamingChannel><videoCodecType>H.265</videoCodecType><videoResolutionWidth>640</videoResolutionWidth>"
                 "<videoResolutionHeight>360</videoResolutionHeight><constantBitRate>256</constantBitRate>"
                 "<maxFrameRate>2000</maxFrameRate><GovLength>200</GovLength>"
                 "<SmartCodec><enabled>true</enabled></SmartCodec></StreamingChannel>"}


def http_client(conn):
    method, uri, headers, body = read_request(conn.makefile("rb"))
    if not check_auth(headers, method):
        reply(conn, "HTTP/1.1", 401, CHALLENGE)
    else:
        if method == "PUT":
            config["xml"] = body
        reply(conn, "HTTP/1.1", 200, body=config["xml"] if method == "GET" else "")
    conn.close()


def rtp_packets():
    seq, out = 65533, []                          # số thứ tự và timestamp đều quay vòng
    base = 0xFFFFFFFF - 4000

    def packet(payload, frame, marker):
        nonlocal seq
        head = struct.pack(">BBHII", 0x80, 96 | (0x80 if marker else 0), seq & 0xFFFF, (base + frame * 4500) & 0xFFFFFFFF, 1)
        seq += 1
        data = head + payload
        out.append(b"$\0" + struct.pack(">H", len(data)) + data)

    chunks = [IDR[1:][i:i + 1400] for i in range(0, len(IDR) - 1, 1400)]
    for i, c in enumerate(chunks):                # FU-A
        flag = (0x80 if i == 0 else 0) | (0x40 if i == len(chunks) - 1 else 0)
        packet(bytes([0x7C, flag | 5]) + c, 0, i == len(chunks) - 1)
    packet(P1, 1, True)
    packet(b"\x18" + b"".join(struct.pack(">H", len(n)) + n for n in (P2A, P2B)), 2, True)  # STAP-A
    seq += 1                                      # mất 1 gói: khung 3 phải bị bỏ
    packet(LOST, 3, True)
    packet(IDR2, 4, True)
    return out


def rtsp_client(conn):
    f = conn.makefile("rb")
    while True:
        req = read_request(f)
        if req is None:
            break
        method, uri, headers, _ = req
        cseq = f"CSeq: {headers['cseq']}\r\n"
        if not check_auth(headers, method):
            reply(conn, "RTSP/1.0", 401, cseq + CHALLENGE)
        elif method == "DESCRIBE":
            sprop = ",".join(base64.b64encode(x).decode() for x in (SPS, PPS))
            sdp = ("v=0\r\nm=video 0 RTP/AVP 96\r\na=control:trackID=1\r\na=rtpmap:96 H264/90000\r\n"
                   f"a=fmtp:96 packetization-mode=1;sprop-parameter-sets={sprop}\r\n"
                   "m=audio 0 RTP/AVP 8\r\na=control:trackID=2\r\n")
            reply(conn, "RTSP/1.0", 200, cseq + f"Content-Base: {uri}/\r\n", sdp)
        elif method == "SETUP":
            assert uri.endswith("/trackID=1"), uri
            reply(conn, "RTSP/1.0", 200, cseq + "Session: 77;timeout=60\r\n")
        elif method == "PLAY":
            reply(conn, "RTSP/1.0", 200, cseq)
            conn.sendall(b"".join(rtp_packets()))
        else:
            break
    conn.close()


def serve(handler):
    s = socket.socket()
    s.bind(("127.0.0.1", 0))
    s.listen(8)

    def loop():
        while True:
            c, _ = s.accept()
            threading.Thread(target=handler, args=(c,), daemon=True).start()
    threading.Thread(target=loop, daemon=True).start()
    return s.getsockname()[1]


def main():
    out = tempfile.mkdtemp()
    sources = [os.path.join(SRC, n + ".java") for n in ("DigestAuth", "Wire", "CameraStreamSetup", "RtspH264Client", "H264Sps")]
    sources.append(os.path.join(os.path.dirname(os.path.abspath(__file__)), "RtspTest.java"))
    subprocess.run([os.path.join(JBR, "bin", "javac"), "-encoding", "utf-8", "-d", out] + sources, check=True)
    r = subprocess.run([os.path.join(JBR, "bin", "java"), "-cp", out, "com.eduxplore.control.record.RtspTest",
                        str(serve(http_client)), str(serve(rtsp_client))], capture_output=True, text=True, timeout=60)
    print(r.stdout + r.stderr)

    frame = lambda key, pts, *nals: f"frame {key} {pts} 1920x1080 {hashlib.md5(b''.join(START + n for n in nals)).hexdigest()}"
    expected = ["changed true", "changed false", "auth-rejected",
                frame(1, 0, IDR), frame(0, 50000, P1), frame(0, 100000, P2A, P2B), frame(1, 200000, IDR2), "done"]
    assert r.stdout.split("\n")[:-1] == expected, "SAI, mong đợi:\n" + "\n".join(expected)
    for part in ("H.264", ">1280<", ">720<", "<constantBitRate>1024<", "<GovLength>40<", "<enabled>false<"):
        assert part in config["xml"], part
    print("OK")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
