import android.content.ClipData;
import android.os.IBinder;
import java.lang.reflect.*;
import java.io.*;

public class ClipDump {
  public static void main(String[] a) throws Exception {
    Class<?> sm = Class.forName("android.os.ServiceManager");
    IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, "clipboard");
    Class<?> stub = Class.forName("android.content.IClipboard$Stub");
    Object iclip = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
    Object r = null;
    for (Method m : iclip.getClass().getMethods()) {
      if (m.getName().equals("getPrimaryClip") && m.getParameterCount() == 2) {
        r = m.invoke(iclip, "com.android.shell", 0);
      }
    }
    if (!(r instanceof ClipData)) { System.out.println("no clip: " + r); return; }
    ClipData cd = (ClipData) r;
    CharSequence t = cd.getItemAt(0).getText();
    String s = t == null ? "" : t.toString();
    String out = a.length > 0 ? a[0] : "/data/local/tmp/clipboard.txt";
    try (Writer w = new OutputStreamWriter(new FileOutputStream(out), "UTF-8")) { w.write(s); }
    String[] lines = s.split("\n", -1);
    System.out.println("len=" + s.length() + " lines=" + lines.length);
    System.out.println("first=" + (lines.length > 0 ? lines[0] : ""));
    System.out.println("second=" + (lines.length > 1 ? lines[1] : ""));
    System.out.println("last=" + (lines.length > 0 ? lines[lines.length - 1] : ""));
    System.out.println("last2=" + (lines.length > 1 ? lines[lines.length - 2] : ""));
  }
}
