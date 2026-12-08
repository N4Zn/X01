package com.eduxplore.control;

import android.app.ActivityManager;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.Process;
import android.util.Log;

/**
 * ControlActivity (display 0) và UnityPlayerActivity (display phụ) chạy trong CÙNG process
 * nhưng ở 2 task RIÊNG BIỆT — bắt buộc do launch cross-display cần FLAG_ACTIVITY_NEW_TASK.
 * Android chỉ dọn đúng 1 task khi user swipe tắt từ Recent Apps — task còn lại (game trên
 * máy chiếu) KHÔNG tự đóng theo, để lại màn hình phụ hiện game "mồ côi" mãi.
 *
 * Service.onTaskRemoved() là cách chính thức duy nhất để bắt sự kiện "task bị tắt qua
 * Recents" (Activity không có callback này) — dùng nó để kill cả process, dọn sạch cả 2
 * display cùng lúc thay vì chỉ 1 bên.
 *
 * Nút STOP (ControlActivity) KHÔNG còn đụng tới task Unity nữa (xem GameControlBridge.
 * OnStopRequested — chỉ dừng game + che đen display, giữ UnityPlayerActivity sống nguyên để
 * né bug Unity tự kill() process lúc Activity destroy), nên onTaskRemoved() ở đây giờ CHỈ
 * còn fire đúng 1 trường hợp: user thật sự swipe 1 trong 2 task qua Recents.
 */
public class TaskRemovedWatcherService extends Service {

    private static final String TAG = "TaskRemovedWatcher";

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /** Mặc định service là STICKY: bị kill xong Android tự dựng lại process → app "tắt không hẳn". */
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Log.i(TAG, "onTaskRemoved: 1 task bị tắt qua Recents — gỡ mọi task rồi kill process");
        super.onTaskRemoved(rootIntent);
        // Gỡ task còn lại TRƯỚC khi kill: nếu activity của nó còn sống, Android coi là crash và mở lại.
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (am != null) for (ActivityManager.AppTask task : am.getAppTasks()) task.finishAndRemoveTask();
        stopSelf();
        Process.killProcess(Process.myPid());
    }
}
