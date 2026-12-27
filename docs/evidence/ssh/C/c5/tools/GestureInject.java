import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import android.view.MotionEvent.PointerCoords;
import android.view.MotionEvent.PointerProperties;
import java.lang.reflect.Method;

public class GestureInject {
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
        Object ret = inject.invoke(im, ev, 1);
        ev.recycle();
        if (ret instanceof Boolean && !((Boolean) ret)) {
            throw new RuntimeException("inject returned false");
        }
    }

    private static void one(int action, long downTime, float x, float y) throws Exception {
        send(action, downTime, SystemClock.uptimeMillis(), new float[]{x}, new float[]{y}, new int[]{0});
    }

    public static void main(String[] args) throws Exception {
        Class<?> cls = Class.forName("android.hardware.input.InputManager");
        im = cls.getMethod("getInstance").invoke(null);
        inject = cls.getMethod("injectInputEvent", InputEvent.class, int.class);
        String mode = args[0];
        if (mode.equals("longpress")) {
            float x = Float.parseFloat(args[1]);
            float y = Float.parseFloat(args[2]);
            int hold = Integer.parseInt(args[3]);
            long t = SystemClock.uptimeMillis();
            one(MotionEvent.ACTION_DOWN, t, x, y);
            SystemClock.sleep(hold);
            one(MotionEvent.ACTION_UP, t, x, y);
            System.out.println("longpress ok");
            return;
        }
        if (mode.equals("doubletap")) {
            float x = Float.parseFloat(args[1]);
            float y = Float.parseFloat(args[2]);
            for (int i = 0; i < 2; i++) {
                long t = SystemClock.uptimeMillis();
                one(MotionEvent.ACTION_DOWN, t, x, y);
                SystemClock.sleep(50);
                one(MotionEvent.ACTION_UP, t, x, y);
                if (i == 0) SystemClock.sleep(90);
            }
            System.out.println("doubletap ok");
            return;
        }
        if (mode.equals("drag")) {
            float x1 = Float.parseFloat(args[1]);
            float y1 = Float.parseFloat(args[2]);
            float x2 = Float.parseFloat(args[3]);
            float y2 = Float.parseFloat(args[4]);
            int hold = Integer.parseInt(args[5]);
            int duration = Integer.parseInt(args[6]);
            int steps = Integer.parseInt(args[7]);
            int holdEnd = args.length > 8 ? Integer.parseInt(args[8]) : 80;
            long t = SystemClock.uptimeMillis();
            one(MotionEvent.ACTION_DOWN, t, x1, y1);
            SystemClock.sleep(hold);
            for (int s = 1; s <= steps; s++) {
                SystemClock.sleep(duration / steps);
                float x = x1 + (x2 - x1) * s / steps;
                float y = y1 + (y2 - y1) * s / steps;
                one(MotionEvent.ACTION_MOVE, t, x, y);
            }
            SystemClock.sleep(holdEnd);
            one(MotionEvent.ACTION_UP, t, x2, y2);
            System.out.println("drag ok");
            return;
        }
        System.out.println("unknown mode");
    }
}
