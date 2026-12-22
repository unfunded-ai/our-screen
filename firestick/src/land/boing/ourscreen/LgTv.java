package land.boing.ourscreen;

import android.os.SystemClock;
import android.util.Log;

import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * The line to the LG TV over Wi-Fi. The TV does volume and mute itself,
 * and passes arrows, OK, Back, Rewind and Forward on to the Fire Stick through the HDMI cable.
 */
class LgTv {
    static final String TAG = "OurScreenTV";
    private final String host;
    private final String clientKey;
    private final String manifest;
    private Ws main;
    private Ws pointer;
    private final LinkedBlockingQueue<String> replies = new LinkedBlockingQueue<>(64);

    LgTv(String host, String clientKey, String manifest) {
        this.host = host.trim();
        this.clientKey = clientKey.trim();
        this.manifest = manifest.trim();
    }

    private boolean isUp() {
        return main != null && main.isOpen() && pointer != null && pointer.isOpen();
    }

    private void closeAll() {
        if (main != null) main.close();
        if (pointer != null) pointer.close();
        main = null;
        pointer = null;
    }

    private void connect() throws Exception {
        closeAll();
        replies.clear();
        long t0 = SystemClock.elapsedRealtime();
        Ws m = Ws.connect("ws://" + host + ":3000", 1500, new Ws.Listener() {
            public void onText(String text) { replies.offer(text); }
            public void onClosed(String why) { Log.i(TAG, "TV line closed: " + why); }
        });
        try {
            String payload = "{\"client-key\":\"" + clientKey + "\"," + manifest.substring(manifest.indexOf('{') + 1);
            m.send("{\"type\":\"register\",\"id\":\"register_0\",\"payload\":" + payload + "}");
            String reg = waitFor("\"registered\"", 2500);
            if (reg == null) throw new IOException("the TV did not let us in");
            m.send("{\"type\":\"request\",\"id\":\"ptr\",\"uri\":\"ssap://com.webos.service.networkinput/getPointerInputSocket\"}");
            String ptr = waitFor("socketPath", 1500);
            if (ptr == null) throw new IOException("the TV gave no key line");
            String path = new JSONObject(ptr).getJSONObject("payload").getString("socketPath");
            Ws p = Ws.connect(path, 1500, new Ws.Listener() {
                public void onText(String text) { }
                public void onClosed(String why) { Log.i(TAG, "TV key line closed: " + why); }
            });
            main = m;
            pointer = p;
            Log.i(TAG, "TV line ready in " + (SystemClock.elapsedRealtime() - t0) + " ms");
        } catch (Exception e) {
            m.close();
            throw e;
        }
    }

    private String waitFor(String needle, long ms) throws InterruptedException {
        long end = SystemClock.elapsedRealtime() + ms;
        while (true) {
            long left = end - SystemClock.elapsedRealtime();
            if (left <= 0) return null;
            String s = replies.poll(left, TimeUnit.MILLISECONDS);
            if (s == null) return null;
            if (s.contains(needle)) return s;
            if (s.contains("\"type\":\"error\"")) { Log.w(TAG, "TV said: " + s); return null; }
        }
    }

    /** Opens the line if it is not open. Returns true when it is ready. */
    synchronized boolean warm() {
        if (isUp()) return true;
        try {
            connect();
            return true;
        } catch (Exception e) {
            Log.w(TAG, "TV line not ready: " + e);
            closeAll();
            return false;
        }
    }

    /**
     * Is the line really alive? A Wi-Fi line can die without a word and still look open; then presses vanish.
     * So the TV gets a small question, and if no answer comes the line is built again.
     */
    synchronized boolean check() {
        if (isUp()) {
            try {
                replies.clear();
                main.send("{\"type\":\"request\",\"id\":\"alive\",\"uri\":\"ssap://audio/getVolume\"}");
                long end = SystemClock.elapsedRealtime() + 2000;
                while (true) {
                    long left = end - SystemClock.elapsedRealtime();
                    String s = left <= 0 ? null : replies.poll(left, TimeUnit.MILLISECONDS);
                    if (s == null) break;
                    if (s.contains("\"alive\"")) return true;   // any answer will do, also a refusal
                }
                Log.w(TAG, "TV line went silent, building it again");
            } catch (Exception e) { Log.w(TAG, "TV line check: " + e); }
            closeAll();
        }
        return warm();
    }

    /** Presses one button on the TV: UP, DOWN, LEFT, RIGHT, ENTER, BACK, REWIND, FASTFORWARD, VOLUMEUP, VOLUMEDOWN, MUTE. */
    synchronized boolean button(String name) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                if (!isUp()) connect();
                pointer.send("type:button\nname:" + name + "\n\n");
                return true;
            } catch (Exception e) {
                Log.w(TAG, "button " + name + " failed: " + e);
                closeAll();
            }
        }
        return false;
    }

    /** Switches the TV off (Power button on the phone remote). */
    synchronized boolean turnOff() {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                if (!isUp()) connect();
                main.send("{\"type\":\"request\",\"id\":\"off\",\"uri\":\"ssap://system/turnOff\"}");
                return true;
            } catch (Exception e) {
                Log.w(TAG, "turn off failed: " + e);
                closeAll();
            }
        }
        return false;
    }

    String host() { return host; }

    synchronized void shutdown() { closeAll(); }
}
