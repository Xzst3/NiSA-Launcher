package io.github.ybshayu.ns.data;

import android.content.Context;

/**
 * One integration point for a verified head unit. Other builds use Android
 * sources. Publish snapshots on the main thread. Keep
 * slow device calls in the adapter, and discard late callbacks after stop().
 */
abstract class VehicleAdapter {
    static VehicleAdapter create() {
        return RkPlatform.supported()?new RkCarAdapter():null;
    }

    interface Listener {
        // A null snapshot means disconnected. Send only the active source.
        void onVehicleState(State state);
        void onVehicleSpeed(float kmh,long measuredAtElapsedMs);
        void onVehicleAudio(VendorAudio controls,DataHub.Music track);
        void onVehicleKey(int key);
        void onOutdoorTemperature(String temperature);
    }

    // A missing value stays unknown, including when the vehicle is parked.
    // Flags use -1 / 0 / 1. A published snapshot is never mutated.
    static final class State {
        RkSignals rk;
        int fuelPercent=-1, rpm=-1, batteryPercent=-1;
        long totalMileage=-1;
        int lights=-1, ignition=-1, accessory=-1, parkingBrake=-1;
        int openDoors=-1;
        String gear;
        float averageLitresPer100Km=Float.NaN, cabinCelsius=Float.NaN;
    }

    abstract void start(Context context,Listener listener);
    abstract void stop();
    abstract void refresh();
    abstract void localSource();
}
