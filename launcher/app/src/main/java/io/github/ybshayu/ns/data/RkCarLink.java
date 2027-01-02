package io.github.ybshayu.ns.data;

import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;

/** rkpx3 KitKat's ICarService wire format. No vendor framework classes in the APK. */
final class RkCarLink {
    interface Sink {
        boolean compatible();
        void connected();
        void event(int type, int what, Bundle data);
        void disconnected();
    }

    private static final String SERVICE = "android.car.server.ICarService";
    private static final String CALLBACK = "android.car.server.ICarCallback";
    private static final int REGISTER = 1, UNREGISTER = 2, REQUEST = 3;
    private static final int[] RETRY_MS = {1000, 3000, 9000, 27000};
    private final Sink sink;
    private volatile Worker active;

    RkCarLink(Sink sink) { this.sink = sink; }

    // Lifecycle calls are serialized by the main thread. All remote calls, including
    // unregister, run off the main thread. Each start has its own queue and callbacks.
    void start(String[] filters) {
        if (active != null) return;
        HandlerThread thread = new HandlerThread("NiSA-car");
        thread.start();
        active = new Worker(thread.getLooper(), filters.clone());
        refresh();
    }

    void stop() {
        final Worker old = active;
        active = null;
        if (old == null) return;
        old.queue.removeCallbacksAndMessages(null);
        old.queue.post(new Runnable() {
            public void run() {
                old.release();
                old.queue.getLooper().quit();
            }
        });
    }

    void refresh() {
        Worker worker = active;
        if (worker == null) return;
        worker.queue.removeCallbacks(worker.refresh);
        worker.queue.post(worker.refresh);
    }

    void execute(final Runnable task) {
        final Worker worker = active;
        if (worker == null) return;
        worker.queue.post(new Runnable() {
            public void run() {
                if (active != worker) return;
                try { task.run(); }
                catch (RuntimeException invalid) { android.util.Log.w("NiSA.car", "Skipped car task"); }
            }
        });
    }

    // Besides reads, only explicit music controls and the Android audio source are allowed.
    int request(int type, int what, Bundle data) throws Exception {
        Worker worker = active;
        if (worker == null || Looper.myLooper() != worker.queue.getLooper()
                || worker.port == null || worker.port.failed)
            throw new IllegalStateException("No car service on this worker");
        if (type == 1 && what == 1) {
            if (data == null || data.getInt("app_id", -1) != RkSignals.LOCAL)
                throw new IllegalArgumentException();
        } else if (type == 4 && what == 2) {
            int fun = data == null ? -1 : data.getInt("bt_fun", -1);
            if (fun != 13 && fun != 15 && fun != 16) throw new IllegalArgumentException();
        } else if (type == 1 && what == 100) {
            if (data == null || !"state.brake".equals(data.getString("key")))
                throw new IllegalArgumentException();
        } else if (!(type == 1 && (what == 4 || what == 9 || what == 102)
                || (type == 2 || type == 4) && what == 1)) {
            throw new IllegalArgumentException();
        }
        try {
            return worker.port.call(REQUEST, type, what, data);
        } catch (Exception failure) {
            // Defer teardown until the caller has unwound its snapshot.
            worker.port.binderDied();
            throw failure;
        }
    }

    private final class Worker implements Runnable {
        final Handler queue;
        final String[] filters;
        Port port;
        int attempts;
        boolean unavailable;

        Worker(Looper looper, String[] filters) {
            this.queue = new Handler(looper);
            this.filters = filters;
        }

        final Runnable refresh = new Runnable() {
            public void run() {
                queue.removeCallbacks(Worker.this);
                attempts = 0;
                Worker.this.run();
            }
        };

        public void run() {
            if (active != this) return;
            try {
                if (port != null && (port.failed || !port.remote.isBinderAlive())) {
                    lost();
                    return;
                }
                // CallbackManager indexes registrations by PID. A refresh of a live
                // session must read another snapshot without registering twice.
                if (port == null) {
                    if (!sink.compatible()) return;
                    IBinder remote = (IBinder) Class.forName("android.os.ServiceManager")
                            .getMethod("getService", String.class).invoke(null, "car");
                    if (remote == null || !SERVICE.equals(remote.getInterfaceDescriptor())) {
                        lost();
                        return;
                    }
                    port = new Port(remote, this);
                    remote.linkToDeath(port, 0);
                    Bundle info = new Bundle();
                    info.putInt("cbk_set", 1 | 2 | 4);
                    info.putStringArray("key_filter", filters);
                    info.putString("name", "NiSA");
                    port.registered = port.call(REGISTER, 0, 0, info) == 1;
                    if (!port.registered) { lost(); return; }
                }
                unavailable = false;
                if (active == this) sink.connected();
                // A snapshot may handle a failed read internally. In that case the
                // death notification is queued, so preserve the existing backoff.
                if (!port.failed) attempts = 0;
            } catch (Exception failed) {
                lost();
            } catch (LinkageError incompatible) {
                lost();
            }
        }

        void release() {
            Port old = port;
            port = null;
            if (old == null) return;
            old.owner = null;
            try { old.remote.unlinkToDeath(old, 0); } catch (RuntimeException gone) { }
            try {
                if (old.registered && old.remote.isBinderAlive())
                    old.call(UNREGISTER, 0, 0, null);
            } catch (Exception gone) { }
        }

        void lost() {
            release();
            if (active != this) return;
            if (!unavailable) {
                unavailable = true;
                try { sink.disconnected(); } catch (RuntimeException ignored) { }
            }
            if (attempts < RETRY_MS.length) queue.postDelayed(this, RETRY_MS[attempts++]);
        }

        void deliver(Port sender, int type, int what, Bundle data) {
            if (sender != port || sender.failed || active != this) return;
            try { sink.event(type, what, data); }
            catch (RuntimeException badEvent) { android.util.Log.w("NiSA.car", "Dropped malformed event"); }
        }
    }

    private static final class Port extends Binder implements IInterface, IBinder.DeathRecipient {
        final IBinder remote;
        volatile Worker owner;
        volatile boolean failed;
        boolean registered;

        Port(IBinder remote, Worker owner) {
            this.remote = remote;
            this.owner = owner;
            attachInterface(this, CALLBACK);
        }

        public IBinder asBinder() { return this; }

        public void binderDied() {
            failed = true;
            final Worker worker = owner;
            if (worker == null) return;
            worker.queue.post(new Runnable() {
                public void run() { if (worker.port == Port.this) worker.lost(); }
            });
        }

        int call(int method, int type, int what, Bundle data) throws RemoteException {
            Parcel in = Parcel.obtain(), out = Parcel.obtain();
            try {
                in.writeInterfaceToken(SERVICE);
                if (method == REQUEST) {
                    in.writeInt(type);
                    in.writeInt(what);
                }
                if (method != UNREGISTER) {
                    in.writeInt(data == null ? 0 : 1);
                    if (data != null) data.writeToParcel(in, 0);
                }
                if (method != REQUEST) in.writeStrongBinder(this);
                if (!remote.transact(method, in, out, 0)) throw new RemoteException();
                out.readException();
                int result = out.readInt();
                if (method == REQUEST && out.readInt() != 0 && data != null)
                    data.readFromParcel(out);
                return result;
            } finally {
                out.recycle();
                in.recycle();
            }
        }

        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags)
                throws RemoteException {
            if (code != 1 && code != 2) return super.onTransact(code, in, out, flags);
            in.enforceInterface(CALLBACK);
            if (code == 2) { // onCarGetClientData: no data supplied by this client.
                if (out != null) {
                    out.writeNoException();
                    out.writeInt(0);
                    out.writeInt(0);
                }
                return true;
            }
            final Worker worker = owner;
            if (worker == null) return true;
            final int type = in.readInt(), what = in.readInt();
            // Drop phonebook entries and sync events before unmarshalling any data.
            if (type == 4 && (what < 65537 || what > 65540)) return true;
            if (type != 1 && type != 2 && type != 4) return true;
            final Bundle data;
            try {
                data = in.readInt() == 0 ? null : Bundle.CREATOR.createFromParcel(in);
            } catch (RuntimeException malformed) { return true; }
            worker.queue.post(new Runnable() {
                public void run() { worker.deliver(Port.this, type, what, data); }
            });
            return true;
        }
    }
}
