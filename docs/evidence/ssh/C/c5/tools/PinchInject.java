import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import android.view.MotionEvent.PointerCoords;
import android.view.MotionEvent.PointerProperties;
import java.lang.reflect.Method;

public class PinchInject {
    private static Object im;
    private static Method inject;

    private static void send(int action, long downTime, long eventTime, float[] xs, float[] ys, int[] ids) throws Exception {
        int n = xs.length;
        PointerProperties[] pp = new PointerProperties[n];
        PointerCoords[] pc = new PointerCoords[n];
        for (int i = 0; i < n; i++) {
            pp[i] = new PointerProperties();
            pp[i].id = ids[i];
            pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            pc[i] = new PointerCoords();
            pc[i].x = xs[i];
            pc[i].y = ys[i];
            pc[i].pressure = 1.0f;
            pc[i].size = 1.0f;
        }
        MotionEvent ev = MotionEvent.obtain(
            downTime, eventTime, action, n, pp, pc,
            0, 0, 1.0f, 1.0f, 0, 0,
            InputDevice.SOURCE_TOUCHSCREEN, 0);
        Object ret = inject.invoke(im, ev, 1); // WAIT_FOR_FINISH
        ev.recycle();
        if (ret instanceof Boolean && !((Boolean) ret)) {
            throw new RuntimeException("inject returned false");
        }
    }

    public static void main(String[] args) throws Exception {
        Class<?> cls = Class.forName("android.hardware.input.InputManager");
        im = cls.getMethod("getInstance").invoke(null);
        inject = cls.getMethod("injectInputEvent", InputEvent.class, int.class);
        String mode = args[0];
        if (mode.equals("tap")) {
            float x = Float.parseFloat(args[1]);
            float y = Float.parseFloat(args[2]);
            long t = SystemClock.uptimeMillis();
            send(MotionEvent.ACTION_DOWN, t, t, new float[]{x}, new float[]{y}, new int[]{0});
            SystemClock.sleep(60);
            send(MotionEvent.ACTION_UP, t, SystemClock.uptimeMillis(), new float[]{x}, new float[]{y}, new int[]{0});
            System.out.println("tap ok");
            return;
        }
        float cx = Float.parseFloat(args[1]);
        float cy = Float.parseFloat(args[2]);
        float d0 = Float.parseFloat(args[3]);
        float d1 = Float.parseFloat(args[4]);
        int duration = Integer.parseInt(args[5]);
        int steps = Integer.parseInt(args[6]);
        long downTime = SystemClock.uptimeMillis();
        // pointer 0 down
        send(MotionEvent.ACTION_DOWN, downTime, downTime,
            new float[]{cx - d0 / 2}, new float[]{cy}, new int[]{0});
        SystemClock.sleep(30);
        // pointer 1 down
        send(MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            downTime, SystemClock.uptimeMillis(),
            new float[]{cx - d0 / 2, cx + d0 / 2}, new float[]{cy, cy}, new int[]{0, 1});
        for (int s = 1; s <= steps; s++) {
            float d = d0 + (d1 - d0) * s / steps;
            SystemClock.sleep(duration / steps);
            send(MotionEvent.ACTION_MOVE, downTime, SystemClock.uptimeMillis(),
                new float[]{cx - d / 2, cx + d / 2}, new float[]{cy, cy}, new int[]{0, 1});
        }
        SystemClock.sleep(60);
        send(MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            downTime, SystemClock.uptimeMillis(),
            new float[]{cx - d1 / 2, cx + d1 / 2}, new float[]{cy, cy}, new int[]{0, 1});
        SystemClock.sleep(20);
        send(MotionEvent.ACTION_UP, downTime, SystemClock.uptimeMillis(),
            new float[]{cx - d1 / 2}, new float[]{cy}, new int[]{0});
        System.out.println("pinch ok d=" + d0 + "->" + d1);
    }
}
