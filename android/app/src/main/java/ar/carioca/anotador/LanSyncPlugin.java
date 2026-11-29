package ar.carioca.anotador;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sincronización entre celulares en la misma WiFi.
 * Cada celular abre un pequeño servidor TCP y se anuncia en la red (NSD / mDNS).
 * Protocolo de una línea: "GET\n" devuelve los datos; "PUSH n\n" + n bytes manda datos.
 * Se usan sockets directos para no depender del tráfico HTTP en claro.
 */
@CapacitorPlugin(name = "LanSync")
public class LanSyncPlugin extends Plugin {
    private static final String TYPE = "_carioca._tcp.";
    private ServerSocket server;
    private volatile String data = "{}";
    private NsdManager nsd;
    private NsdManager.RegistrationListener regL;
    private NsdManager.DiscoveryListener discL;
    private WifiManager.MulticastLock lock;
    private volatile String myName = "";
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object resolveLock = new Object();

    @PluginMethod
    public void start(PluginCall call) {
        String name = call.getString("name", "Carioca");
        try {
            if (server == null) {
                server = new ServerSocket(0);
                pool.execute(this::serve);
            }
            int port = server.getLocalPort();
            nsd = (NsdManager) getContext().getSystemService(Context.NSD_SERVICE);
            if (lock == null) {
                WifiManager wm = (WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm != null) {
                    lock = wm.createMulticastLock("carioca");
                    lock.setReferenceCounted(false);
                    lock.acquire();
                }
            }
            register(name, port);
            discover();
            JSObject r = new JSObject();
            r.put("port", port);
            r.put("ip", localIp());
            call.resolve(r);
        } catch (Exception e) {
            call.reject("No se pudo iniciar la red: " + e.getMessage());
        }
    }

    @PluginMethod
    public void setData(PluginCall call) {
        String d = call.getString("data", "{}");
        data = d == null ? "{}" : d;
        call.resolve();
    }

    @PluginMethod
    public void info(PluginCall call) {
        JSObject r = new JSObject();
        r.put("port", server == null ? 0 : server.getLocalPort());
        r.put("ip", localIp());
        r.put("name", myName);
        call.resolve(r);
    }

    @PluginMethod
    public void fetch(PluginCall call) {
        final String host = call.getString("host");
        final int port = call.getInt("port", 0);
        pool.execute(() -> {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(host, port), 4000);
                s.setSoTimeout(10000);
                OutputStream out = s.getOutputStream();
                out.write("GET\n".getBytes(StandardCharsets.UTF_8));
                out.flush();
                String body = readAll(s.getInputStream());
                JSObject r = new JSObject();
                r.put("data", body);
                call.resolve(r);
            } catch (Exception e) {
                call.reject("Sin respuesta de " + host + ": " + e.getMessage());
            }
        });
    }

    @PluginMethod
    public void push(PluginCall call) {
        final String host = call.getString("host");
        final int port = call.getInt("port", 0);
        final String d = call.getString("data", "{}");
        pool.execute(() -> {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(host, port), 4000);
                s.setSoTimeout(10000);
                byte[] b = (d == null ? "{}" : d).getBytes(StandardCharsets.UTF_8);
                OutputStream out = s.getOutputStream();
                out.write(("PUSH " + b.length + "\n").getBytes(StandardCharsets.UTF_8));
                out.write(b);
                out.flush();
                readAll(s.getInputStream());
                call.resolve();
            } catch (Exception e) {
                call.reject("No se pudo mandar a " + host + ": " + e.getMessage());
            }
        });
    }

    @PluginMethod
    public void stop(PluginCall call) {
        cleanup();
        call.resolve();
    }

    private void serve() {
        while (server != null && !server.isClosed()) {
            try {
                final Socket s = server.accept();
                pool.execute(() -> handle(s));
            } catch (IOException e) {
                return;
            }
        }
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(10000);
            InputStream in = s.getInputStream();
            String line = readLine(in);
            OutputStream out = s.getOutputStream();
            if (line.startsWith("GET")) {
                out.write(data.getBytes(StandardCharsets.UTF_8));
            } else if (line.startsWith("PUSH ")) {
                int n = Integer.parseInt(line.substring(5).trim());
                if (n < 0 || n > 20 * 1024 * 1024) throw new IOException("tamaño inválido");
                byte[] b = new byte[n];
                int off = 0;
                while (off < n) {
                    int k = in.read(b, off, n - off);
                    if (k < 0) throw new IOException("cortado");
                    off += k;
                }
                JSObject o = new JSObject();
                o.put("data", new String(b, StandardCharsets.UTF_8));
                o.put("from", s.getInetAddress().getHostAddress());
                notifyListeners("push", o);
                out.write("OK".getBytes(StandardCharsets.UTF_8));
            }
            out.flush();
        } catch (Exception ignored) {
        } finally {
            try { s.close(); } catch (IOException ignored) {}
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1 && c != '\n') {
            b.write(c);
            if (b.size() > 64) break;
        }
        return b.toString("UTF-8");
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int k;
        while ((k = in.read(buf)) != -1) b.write(buf, 0, k);
        return b.toString("UTF-8");
    }

    private void register(String name, int port) {
        if (nsd == null) return;
        if (regL != null) {
            try { nsd.unregisterService(regL); } catch (Exception ignored) {}
        }
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceName(name);
        info.setServiceType(TYPE);
        info.setPort(port);
        regL = new NsdManager.RegistrationListener() {
            @Override public void onServiceRegistered(NsdServiceInfo si) { myName = si.getServiceName(); }
            @Override public void onRegistrationFailed(NsdServiceInfo si, int err) {}
            @Override public void onServiceUnregistered(NsdServiceInfo si) {}
            @Override public void onUnregistrationFailed(NsdServiceInfo si, int err) {}
        };
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, regL);
    }

    private void discover() {
        if (nsd == null) return;
        if (discL != null) {
            try { nsd.stopServiceDiscovery(discL); } catch (Exception ignored) {}
        }
        discL = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}
            @Override public void onStartDiscoveryFailed(String t, int err) {}
            @Override public void onStopDiscoveryFailed(String t, int err) {}
            @Override public void onServiceFound(NsdServiceInfo si) {
                if (si.getServiceName() != null && si.getServiceName().equals(myName)) return;
                resolve(si, 0);
            }
            @Override public void onServiceLost(NsdServiceInfo si) {
                JSObject o = new JSObject();
                o.put("name", si.getServiceName());
                notifyListeners("lost", o);
            }
        };
        nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, discL);
    }

    @SuppressWarnings("deprecation")
    private void resolve(final NsdServiceInfo si, final int tries) {
        if (nsd == null || tries > 5) return;
        synchronized (resolveLock) {
            try {
                nsd.resolveService(si, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo s, int err) {
                        main.postDelayed(() -> resolve(si, tries + 1), 400L * (tries + 1));
                    }
                    @Override public void onServiceResolved(NsdServiceInfo r) {
                        InetAddress h = r.getHost();
                        if (h == null) return;
                        JSObject o = new JSObject();
                        o.put("name", r.getServiceName());
                        o.put("host", h.getHostAddress());
                        o.put("port", r.getPort());
                        notifyListeners("peer", o);
                    }
                });
            } catch (Exception e) {
                main.postDelayed(() -> resolve(si, tries + 1), 400L * (tries + 1));
            }
        }
    }

    private static String localIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return "";
    }

    private void cleanup() {
        try { if (nsd != null && discL != null) nsd.stopServiceDiscovery(discL); } catch (Exception ignored) {}
        try { if (nsd != null && regL != null) nsd.unregisterService(regL); } catch (Exception ignored) {}
        discL = null;
        regL = null;
        try { if (server != null) server.close(); } catch (IOException ignored) {}
        server = null;
        try { if (lock != null && lock.isHeld()) lock.release(); } catch (Exception ignored) {}
        lock = null;
    }

    @Override
    protected void handleOnDestroy() {
        cleanup();
        pool.shutdownNow();
    }
}
