package mascotagent;

import android.content.*;
import android.hardware.*;
import android.media.*;
import android.os.*;

/**
 * センサーと電子音を活動中だけ確保する。外部アプリ・ファイルは操作しない。
 */
final class DeviceEffects implements SensorEventListener {

	final Context context;

	final Model model;

	final World world;

	final SensorManager sensors;

	boolean registered;

	ToneGenerator tone;

	int toneVolume = -1;

	long lastTilt;

	/**
	 * モデル・行動エンジンと端末のセンサーサービスを関連付ける。
	 */
	DeviceEffects(Context c, Model m, World w) {
		context = c;
		model = m;
		world = w;
		sensors = c.getSystemService(SensorManager.class);
	}

	/**
	 * 利用可能な加速度センサーを活動中だけ登録し、二重登録を防ぐ。
	 */
	void start() {
		if (!registered && sensors != null) {
			Sensor sensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
			if (sensor != null)
				registered = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI);
		}
	}

	/**
	 * センサー通知と音声リソースを解除し、非表示時の負荷を残さない。
	 */
	void stop() {
		if (sensors != null)
			sensors.unregisterListener(this);
		registered = false;
		if (tone != null) {
			tone.release();
			tone = null;
			toneVolume = -1;
		}
	}

	/**
	 * 設定音量の電子音と、許可された振動で操作結果を伝える。
	 */
	void feedback() {
		if (model.sound && model.volume > 0)
			try {
				if (tone == null || toneVolume != model.volume) {
					if (tone != null)
						tone.release();
					tone = new ToneGenerator(AudioManager.STREAM_MUSIC, model.volume);
					toneVolume = model.volume;
				}
				tone.startTone(ToneGenerator.TONE_PROP_BEEP, 70);
			} catch (RuntimeException ignored) {
				/* 音声出力が利用できなくても操作は継続する。 */
			}
		if (model.vibration) {
			Vibrator vibrator = context.getSystemService(Vibrator.class);
			if (vibrator != null && vibrator.hasVibrator())
				vibrator.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE));
		}
	}

	/**
	 * 端末の傾きを間引いて読み取り、飛行中の個体に風向きとして反映する。
	 */
	@Override
	public void onSensorChanged(SensorEvent event) {
		// 大きな傾きのときだけ風として反映。毎回のセンサー通知で再描画しない。
		long now = SystemClock.elapsedRealtime();
		if (!model.autonomous || model.focus || model.powerSaving || now - lastTilt < 250)
			return;
		lastTilt = now;
		if (Math.abs(event.values[0]) < 2)
			return;
		for (World.Actor actor : world.actors)
			if (actor.state == World.State.FLY && !actor.flock)
				actor.vx = World.clamp(-event.values[0] * .02, -.18, .18);
	}

	/**
	 * センサー精度の通知を受け取る。現在は精度による動作変更を行わない。
	 */
	@Override
	public void onAccuracyChanged(Sensor sensor, int accuracy) {
	}
}

