package mascotagent;

import java.nio.file.*;
import java.util.*;

import android.content.Context;
import android.os.*;

/**
 * UIと常駐サービスは同一メインスレッド・同一セーブを使用する。
 */
final class Session {

	private static Session instance;

	final IconStore icons;

	final Model model = new Model(new Random());

	final World world = new World(model);

	final Path file;

	final Context context;

	final DeviceEffects effects;

	final Handler handler = new Handler(Looper.getMainLooper());

	boolean playing, overlay, screenOn = true, saveBlocked;

	String error = "";

	long last = 0, saved = 0;

	final Runnable loop = new Runnable() {

		/**
		 * 予約された更新を実行する。活動状態に応じて次の処理を予約する。
		 */
		public void run() {
			if (!playing && !overlay)
				return;
			PowerManager power = context.getSystemService(PowerManager.class);
			screenOn = power == null || power.isInteractive();
			if (screenOn && !model.focus && !model.powerSaving)
				effects.start();
			else
				effects.stop();
			long now = SystemClock.elapsedRealtime();
			if (screenOn) {
				world.tick(last == 0 ? 0 : Math.min(.1, (now - last) / 1000.));
				if (now - saved > 30000) {
					save();
					saved = now;
				}
			}
			last = now;
			handler.postDelayed(this, screenOn ? frameDelay() : 1000);
		}
	};

	/**
	 * アプリケーションの内部保存先を用意し、保存本体または直前バックアップを復元する。
	 */
	private Session(Context c) {
		context = c;
		// プレイ画面・常駐表示・壁紙で同じ同梱キャラクター画像を共有する。
		Art.load(c.getResources());
		icons = new IconStore(c);
		effects = new DeviceEffects(c, model, world);
		file = c.getFilesDir().toPath().resolve("save.properties");
		try {
			model.load(file);
		} catch (Exception e) {
			try {
				Path backup = file.resolveSibling("save.properties.bak");
				if (!Files.exists(backup))
					throw e;
				model.load(backup);
				error = "直前のバックアップから復旧しました";
			} catch (Exception restore) {
				saveBlocked = true;
				error = "保存読込失敗（自動保存停止。復元または初期化してください）: " + e.getMessage();
				model.starter();
			}
		}
	}

	/**
	 * ActivityではなくApplication Contextから共有セッションを取得する。
	 */
	static Session get(Context c) {
		if (instance == null)
			instance = new Session(c.getApplicationContext());
		return instance;
	}

	/**
	 * 保存失敗後の保護状態を確認し、保存結果を画面向けメッセージへ反映する。
	 */
	void save() {
		if (saveBlocked)
			return;
		try {
			model.save(file);
			error = "";
		} catch (Exception e) {
			error = "保存失敗: " + e.getMessage();
		}
	}

	/**
	 * 状態変更時だけ再予約する。画面も常駐も終了した後はタイマーを残さない。
	 */
	void refresh() {
		handler.removeCallbacks(loop);
		last = 0;
		if (playing || overlay)
			handler.post(loop);
		else
			effects.stop();
	}

	/**
	 * アプリ設定・OS省電力・残量を参照し、更新周期を通常または低頻度へ切り替える。
	 */
	int frameDelay() {
		PowerManager power = context.getSystemService(PowerManager.class);
		BatteryManager battery = context.getSystemService(BatteryManager.class);
		int level = battery == null ? -1 : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
		return model.powerSaving || model.idleMode || (power != null && power.isPowerSaveMode())
				|| (level >= 0 && level <= 15) ? 100 : 33;
	}
}

