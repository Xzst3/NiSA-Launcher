package io.github.ybshayu.ns.data;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static io.github.ybshayu.ns.data.VendorAudio.Action.*;

public final class RkAudioStateTest {
    private static byte[] parcel(int... numbers) {
        ByteBuffer out = ByteBuffer.allocate(numbers.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int number : numbers) out.putInt(number);
        return out.array();
    }
    public static void main(String[] args) {
        RkAudioState bt = new RkAudioState();
        assert !bt.known() && !bt.connected();
        assert bt.snapshot(parcel(1,0,3,2,1,2,0,0));
        assert bt.known() && bt.connected() && bt.playing() && !bt.inCall();
        assert bt.btFunction(PLAY)==0 && bt.btFunction(PAUSE)==13;
        assert bt.btFunction(PREVIOUS)==16 && bt.btFunction(NEXT)==15 && bt.btFunction(SEEK)==0;
        bt.update(65539,2);
        assert !bt.playing() && bt.btFunction(PAUSE)==0 && bt.btFunction(PLAY)==13;
        for (int h=4; h<=6; h++) {
            bt.update(65538,h);
            assert bt.inCall() && !bt.playing() && bt.btFunction(PLAY)==0 && bt.btFunction(NEXT)==0;
        }
        bt.update(65538,3);
        bt.update(65540,1);
        assert bt.inCall() && bt.btFunction(PREVIOUS)==0;
        bt.update(65540,0);
        bt.update(65539,3);
        assert bt.connected() && !bt.streaming() && bt.btFunction(PLAY)==0;
        bt.update(65538,1);
        assert !bt.connected() && bt.on();
        bt.update(65537,2);
        assert bt.known() && !bt.on() && !bt.connected();
        assert !bt.snapshot(parcel(1,0,3,2,1));
        assert !bt.snapshot(parcel(1,0,3,2,44,0)) && !bt.known();
        bt.update(65538,3);
        bt.update(65539,1);
        assert bt.playing() && bt.on();
        bt.update(65538,1);
        assert bt.connected() && bt.playing();
        bt.update(65539,3);
        assert !bt.connected() && !bt.playing();
        assert "FM 98.7 MHz".equals(RkAudioState.frequency(parcel(0,2,9870,0)));
        assert "FM 96.05 MHz".equals(RkAudioState.frequency(parcel(1,1,9605)));
        assert "AM 756 kHz".equals(RkAudioState.frequency(parcel(5,1,756)));
        assert RkAudioState.frequency(null).isEmpty();
        assert RkAudioState.frequency(parcel(0,0,0)).isEmpty();
        assert RkAudioState.frequency(parcel(100,0,9870)).isEmpty();
        assert "曲目".equals(RkAudioState.fileTitle("/mnt/music/曲目.flac"));
        assert RkAudioState.fileTitle("content://private/track").isEmpty();
        assert RkAudioState.text("<unknown>").isEmpty();
        System.out.println("RkAudioStateTest passed");
    }
}
