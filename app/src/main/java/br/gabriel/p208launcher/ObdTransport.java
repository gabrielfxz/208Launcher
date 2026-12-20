package br.gabriel.p208launcher;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Transporte unificado para adaptadores ELM327:
 * - Bluetooth clássico SPP (UUID 1101)
 * - Wi-Fi TCP (ex.: 192.168.0.10:35000)
 * - Bluetooth Low Energy (GATT FFF0/FFE0)
 */
interface ObdTransport {
    InputStream getInputStream() throws IOException;
    OutputStream getOutputStream() throws IOException;
    void close();

    UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    UUID CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB");

    /** Conexão via Bluetooth clássico SPP (padrão ou variantes diretas/inseguras). */
    final class SppTransport implements ObdTransport {
        private final BluetoothSocket socket;

        SppTransport(BluetoothAdapter adapter, String mac) throws IOException {
            this(adapter, mac, "spp");
        }

        SppTransport(BluetoothAdapter adapter, String mac, String variant) throws IOException {
            BluetoothDevice device = adapter.getRemoteDevice(mac);
            try { adapter.cancelDiscovery(); } catch (SecurityException ignored) { }
            BluetoothSocket s;
            try {
                if ("spp_insecure".equals(variant)) {
                    s = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID);
                    s.connect();
                } else if ("spp_insecure_ch1".equals(variant)) {
                    s = (BluetoothSocket) device.getClass()
                            .getMethod("createInsecureRfcommSocket", int.class).invoke(device, 1);
                    s.connect();
                } else if ("spp_ch1".equals(variant)) {
                    s = (BluetoothSocket) device.getClass()
                            .getMethod("createRfcommSocket", int.class).invoke(device, 1);
                    s.connect();
                } else {
                    try {
                        s = device.createRfcommSocketToServiceRecord(SPP_UUID);
                        s.connect();
                    } catch (Exception first) {
                        s = (BluetoothSocket) device.getClass()
                                .getMethod("createRfcommSocket", int.class).invoke(device, 1);
                        s.connect();
                    }
                }
            } catch (Exception e) {
                throw new IOException("Falha " + variant + ": " + e.getMessage(), e);
            }
            this.socket = s;
        }

        @Override public InputStream getInputStream() throws IOException { return socket.getInputStream(); }
        @Override public OutputStream getOutputStream() throws IOException { return socket.getOutputStream(); }
        @Override public void close() {
            try { socket.close(); } catch (Exception ignored) { }
        }
    }

    /** Conexão via Wi-Fi TCP (adaptadores ELM327 Wi-Fi). */
    final class WifiTransport implements ObdTransport {
        private final Socket socket;

        WifiTransport(String host, int port) throws IOException {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, port), 5000);
            s.setSoTimeout(4000);
            this.socket = s;
        }

        @Override public InputStream getInputStream() throws IOException { return socket.getInputStream(); }
        @Override public OutputStream getOutputStream() throws IOException { return socket.getOutputStream(); }
        @Override public void close() {
            try { socket.close(); } catch (Exception ignored) { }
        }
    }

    /** Conexão via BLE GATT (adaptadores ELM327 BLE com serviço FFF0/FFE0/18F0). */
    final class BleTransport implements ObdTransport {
        private final BluetoothGatt gatt;
        private final PipedInputStream pipeIn;
        private final PipedOutputStream pipeOut;
        private volatile BluetoothGattCharacteristic writeChar;
        private final OutputStream outStream;

        BleTransport(Context ctx, BluetoothAdapter adapter, String mac) throws IOException {
            BluetoothDevice device = adapter.getRemoteDevice(mac);
            this.pipeOut = new PipedOutputStream();
            this.pipeIn = new PipedInputStream(pipeOut, 4096);
            final CountDownLatch ready = new CountDownLatch(1);
            final boolean[] ok = {false};

            BluetoothGattCallback cb = new BluetoothGattCallback() {
                @Override public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        try { g.discoverServices(); } catch (SecurityException ignored) { ready.countDown(); }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        ready.countDown();
                        try { pipeOut.close(); } catch (Exception ignored) { }
                    }
                }

                @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
                    BluetoothGattCharacteristic rx = null, tx = null;
                    for (BluetoothGattService svc : g.getServices()) {
                        String u = svc.getUuid().toString().toLowerCase(java.util.Locale.ROOT);
                        if (!u.contains("fff0") && !u.contains("ffe0") && !u.contains("18f0")) continue;
                        for (BluetoothGattCharacteristic ch : svc.getCharacteristics()) {
                            int props = ch.getProperties();
                            if (rx == null && (props & (BluetoothGattCharacteristic.PROPERTY_NOTIFY
                                    | BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0) {
                                rx = ch;
                            }
                            if (tx == null && (props & (BluetoothGattCharacteristic.PROPERTY_WRITE
                                    | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0) {
                                tx = ch;
                            }
                        }
                    }
                    if (rx != null && tx != null) {
                        writeChar = tx;
                        try {
                            g.setCharacteristicNotification(rx, true);
                            BluetoothGattDescriptor cccd = rx.getDescriptor(CCCD_UUID);
                            if (cccd != null) {
                                cccd.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                                g.writeDescriptor(cccd);
                            }
                            ok[0] = true;
                        } catch (SecurityException ignored) { }
                    }
                    ready.countDown();
                }

                @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch) {
                    byte[] data = ch.getValue();
                    if (data != null && data.length > 0) {
                        try {
                            pipeOut.write(data);
                            pipeOut.flush();
                        } catch (IOException ignored) { }
                    }
                }
            };

            try {
                this.gatt = device.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE);
            } catch (SecurityException e) {
                throw new IOException("Sem permissão BLE", e);
            }
            try {
                if (!ready.await(8, TimeUnit.SECONDS) || !ok[0]) {
                    close();
                    throw new IOException("Serviço ELM327 BLE não encontrado");
                }
            } catch (InterruptedException e) {
                close();
                throw new IOException("BLE interrompido", e);
            }

            this.outStream = new OutputStream() {
                @Override public void write(int b) throws IOException {
                    write(new byte[]{(byte) b}, 0, 1);
                }

                @Override public void write(byte[] b, int off, int len) throws IOException {
                    BluetoothGattCharacteristic ch = writeChar;
                    if (ch == null || gatt == null) throw new IOException("BLE fechado");
                    byte[] chunk = new byte[len];
                    System.arraycopy(b, off, chunk, 0, len);
                    ch.setValue(chunk);
                    try {
                        if (!gatt.writeCharacteristic(ch)) throw new IOException("Falha escrita BLE");
                    } catch (SecurityException e) {
                        throw new IOException("Sem permissão BLE", e);
                    }
                }
            };
        }

        @Override public InputStream getInputStream() { return pipeIn; }
        @Override public OutputStream getOutputStream() { return outStream; }
        @Override public void close() {
            try { pipeOut.close(); } catch (Exception ignored) { }
            try { pipeIn.close(); } catch (Exception ignored) { }
            if (gatt != null) {
                try { gatt.disconnect(); gatt.close(); } catch (Exception ignored) { }
            }
        }
    }
}
