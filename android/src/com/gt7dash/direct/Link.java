package com.gt7dash.direct;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;

/** Talks to the console directly: heartbeat to UDP 33739, telemetry back on UDP 33740. */
final class Link extends Thread {
    private static final int CONSOLE_PORT = 33739, LOCAL_PORT = 33740;
    private final Context context;
    private final Telemetry state;
    private volatile boolean running = true;
    private volatile String manualIp;
    private volatile DatagramSocket socket;
    volatile String localIp = "";
    volatile String consoleIp = "";
    static final int OK = 0, NO_NETWORK = 1, NO_WIFI = 2;
    volatile int problem = OK;

    Link(Context context, Telemetry state, String manualIp) {
        super("gt7-link");
        this.context = context;
        this.state = state;
        this.manualIp = manualIp;
    }

    void setManualIp(String ip) { manualIp = ip; consoleIp = ""; }

    void close() {
        running = false;
        DatagramSocket s = socket;
        if (s != null) s.close();
        interrupt();
    }

    @Override public void run() {
        while (running) {
            try {
                session();
            } catch (Exception e) {
                if (running) problem = NO_NETWORK;
            } finally {
                DatagramSocket s = socket;
                if (s != null) s.close();
                socket = null;
            }
            if (running) try { Thread.sleep(1000); } catch (InterruptedException e) { /* closing */ }
        }
    }

    private void session() throws Exception {
        DatagramSocket s = new DatagramSocket(null);
        socket = s;
        s.setReuseAddress(true);
        s.setBroadcast(true);
        s.bind(new InetSocketAddress(LOCAL_PORT));
        s.setSoTimeout(500);
        boolean wifi = useWifi(s);
        problem = wifi ? OK : NO_WIFI;
        byte[] buffer = new byte[2048];
        long opened = SystemClock.elapsedRealtime(), lastBeat = -1000, lastGood = opened;
        InetAddress console = null;
        while (running) {
            long now = SystemClock.elapsedRealtime();
            if (console != null && now - lastGood > 5000) { console = null; consoleIp = ""; }
            // Reopen now and then while searching, so a changed Wi-Fi network is picked up.
            if (console == null && now - Math.max(opened, lastGood) > 15000) return;
            if (now - lastBeat >= 1000) {
                lastBeat = now;
                byte[] beat = {'C'};
                for (InetAddress to : console != null ? java.util.Collections.singleton(console) : targets())
                    try {
                        s.send(new DatagramPacket(beat, 1, to, CONSOLE_PORT));
                    } catch (java.io.IOException e) { /* try the remaining addresses */ }
            }
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                s.receive(packet);
            } catch (SocketTimeoutException e) {
                continue;
            }
            now = SystemClock.elapsedRealtime();
            if (state.accept(buffer, packet.getLength(), now)) {
                lastGood = now;
                problem = OK;
                if (!packet.getAddress().equals(console)) {
                    console = packet.getAddress();
                    consoleIp = console.getHostAddress();
                }
            }
        }
    }

    /** Keeps traffic on Wi-Fi even when Android prefers mobile data. */
    private boolean useWifi(DatagramSocket s) {
        ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities c = manager.getNetworkCapabilities(network);
            if (c == null || c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                || !(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) continue;
            try {
                network.bindSocket(s);
                return true;
            } catch (java.io.IOException e) { /* use the next network */ }
        }
        return false;
    }

    private Set<InetAddress> targets() throws Exception {
        Set<InetAddress> out = new LinkedHashSet<InetAddress>();
        String ip = manualIp;
        if (ip.length() > 0) {
            out.add(InetAddress.getByAddress(parseIp(ip)));
            return out;
        }
        String own = "";
        Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
        while (all != null && all.hasMoreElements()) {
            NetworkInterface n = all.nextElement();
            if (!n.isUp() || n.isLoopback()) continue;
            for (InterfaceAddress a : n.getInterfaceAddresses())
                if (a.getBroadcast() != null && a.getAddress() instanceof Inet4Address) {
                    out.add(a.getBroadcast());
                    if (own.length() == 0 || n.getName().startsWith("wlan")) own = a.getAddress().getHostAddress();
                }
        }
        localIp = own;
        out.add(InetAddress.getByAddress(new byte[] {-1, -1, -1, -1}));
        return out;
    }

    /** Null when the text is not an IPv4 address. */
    static byte[] parseIp(String text) {
        String[] parts = text.trim().split("\\.", -1);
        if (parts.length != 4) return null;
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            if (!parts[i].matches("\\d{1,3}") || Integer.parseInt(parts[i]) > 255) return null;
            out[i] = (byte) Integer.parseInt(parts[i]);
        }
        return out;
    }
}
