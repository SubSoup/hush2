package com.subsoup.hush2.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class IntifaceClient implements WebSocket.Listener {
    private static final double MAX = 1;

    private final AtomicInteger id = new AtomicInteger(1);
    private volatile WebSocket ws;
    private volatile int deviceIndex = -1;
    private final StringBuilder buf = new StringBuilder();
    private CompletableFuture<Object> tail = CompletableFuture.completedFuture(null);

    public void connect() {
        HttpClient.newHttpClient().newWebSocketBuilder()
            .buildAsync(URI.create("ws://127.0.0.1:12345"), this)
            .thenAccept(w -> {
                ws = w;
                System.out.println("[Hush2] connected to Intiface");
                send("[{\"RequestServerInfo\":{\"Id\":" + id.getAndIncrement()
                    + ",\"ClientName\":\"Hush2\",\"MessageVersion\":3}}]");
            })
            .exceptionally(e -> {
                System.out.println("[Hush2] Could not connect to Intiface. Is the server started?");
                return null;
            });
    }

    @Override
    public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
        buf.append(data);
        if (last) {
            String msg = buf.toString();
            buf.setLength(0);
            if (msg.contains("ServerInfo")) {
                send("[{\"StartScanning\":{\"Id\":" + id.getAndIncrement() + "}}]");
                send("[{\"RequestDeviceList\":{\"Id\":" + id.getAndIncrement() + "}}]");
            }
            if (msg.contains("DeviceAdded") || msg.contains("DeviceList")) {
                Matcher m = Pattern.compile("\"DeviceIndex\"\\s*:\\s*(\\d+)").matcher(msg);
                if (m.find()) {
                    deviceIndex = Integer.parseInt(m.group(1));
                    System.out.println("[Hush2] Device found, index " + deviceIndex);
                    new Thread(() -> {
                        try {
                            setIntensity(0.4);
                            Thread.sleep(1500);
                            setIntensity(0);
                        } catch (InterruptedException ignored) {}
                    }).start();
                }
            }
        }
        w.request(1);
        return null;
    }

    public void setIntensity(double v) {
        if (ws == null || deviceIndex < 0) return;
        v = Math.max(0, Math.min(MAX, v));
        send("[{\"ScalarCmd\":{\"Id\":" + id.getAndIncrement() + ",\"DeviceIndex\":" + deviceIndex
            + ",\"Scalars\":[{\"Index\":0,\"Scalar\":" + v + ",\"ActuatorType\":\"Vibrate\"}]}}]");
    }

    public void stop() {
        setIntensity(0);
    }

    private synchronized void send(String s) {
        if (ws == null) return;
        tail = tail.handle((r, e) -> (Object) null)
                   .thenCompose(x -> ws.sendText(s, true).handle((r, e) -> (Object) null));
    }
}