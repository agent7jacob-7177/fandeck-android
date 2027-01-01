package check.tone;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.IBinder;
import android.util.Log;

/** "Music from another app": holds audio focus, loops a quiet tone and logs every focus change. */
public class Player extends Service {
    private AudioTrack track;

    public IBinder onBind(Intent intent) {
        return null;
    }

    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("t", "t", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "t").setSmallIcon(android.R.drawable.ic_media_play).build());
        int got = getSystemService(AudioManager.class).requestAudioFocus(
                change -> Log.i("ToneFocus", "change " + change), AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        short[] data = new short[44100];
        for (int i = 0; i < data.length; i++) data[i] = (short) (3000 * Math.sin(2 * Math.PI * 440 * i / 44100));
        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(44100)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.length * 2).build();
        track.write(data, 0, data.length);
        track.setLoopPoints(0, data.length, -1);
        track.play();
        Log.i("ToneFocus", "playing, focus request " + got);
        return START_STICKY;
    }

    public void onDestroy() {
        track.release();
    }
}
