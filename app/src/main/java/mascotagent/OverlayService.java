package mascotagent;

import java.util.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;

/**
 * 小さな個別ウィンドウのみ使用。画面全体のタッチを奪わない。
 */
public final class OverlayService extends Service {

	final Handler h = new Handler(Looper.getMainLooper());

	Session s;

	WindowManager wm;

	final Map<World.Actor, PetView> views = new IdentityHashMap<>();

	boolean registered;

	final BroadcastReceiver screen = new BroadcastReceiver() {

		/**
		 * 画面消灯・点灯を受け取り、非表示時の常駐ウィンドウを片づける。
		 */
		public void onReceive(Context c, Intent i) {
			s.screenOn = !Intent.ACTION_SCREEN_OFF.equals(i.getAction());
			if (!s.screenOn)
				clear();
		}
	};

	final Runnable loop = new Runnable() {

		/**
		 * 予約された更新を実行する。活動状態に応じて次の処理を予約する。
		 */
		public void run() {
			if (!Settings.canDrawOverlays(OverlayService.this)) {
				stopSelf();
				return;
			}
			if (!s.screenOn || s.playing || s.model.focus) {
				clear();
			} else {
				int sw = width(), sh = height();
				for (World.Actor a : new ArrayList<>(views.keySet()))
					if (!s.world.actors.contains(a) || a.x < -.1 || a.x > 1.1)
						remove(a);
				for (World.Actor a : s.world.actors) {
					if (a.x < -.1 || a.x > 1.1)
						continue;
					int size = (int) (Math.min(sw, sh) * .15 * s.model.size / 100 * (a.flock ? .65 : 1));
					size = Math.max(32, Math.min(Math.min(sw, sh), size));
					PetView v = views.get(a);
					WindowManager.LayoutParams lp = new WindowManager.LayoutParams(size, size,
							WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
							WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
									| WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
									| (a.flock ? WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE : 0),
							PixelFormat.TRANSLUCENT);
					lp.gravity = Gravity.TOP | Gravity.LEFT;
					lp.x = (int) (a.x * sw - size / 2);
					lp.y = (int) (a.y * sh - size * .8);
					if (!a.flock) {
						lp.x = Math.max(0, Math.min(sw - size, lp.x));
						lp.y = Math.max(0, Math.min(sh - size, lp.y));
					}
					try {
						if (v == null) {
							v = new PetView(a);
							wm.addView(v, lp);
							views.put(a, v);
						} else
							wm.updateViewLayout(v, lp);
						v.invalidate();
					} catch (Exception e) {
						remove(a);
					}
				}
			}
			h.postDelayed(this, s.screenOn ? Math.max(50, s.frameDelay()) : 1000);
		}
	};

	/**
	 * 共有セッションと画面サイズ取得先を準備し、画面点灯・消灯の通知を登録する。
	 */
	@Override
	public void onCreate() {
		super.onCreate();
		s = Session.get(this);
		wm = (WindowManager) getSystemService(WINDOW_SERVICE);
		s.screenOn = ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
		IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
		f.addAction(Intent.ACTION_SCREEN_OFF);
		if (Build.VERSION.SDK_INT >= 33)
			registerReceiver(screen, f, Context.RECEIVER_NOT_EXPORTED);
		else
			registerReceiver(screen, f);
		registered = true;
	}

	/**
	 * 通知の操作を処理し、権限を確認して常駐表示を開始する。
	 */
	@Override
	public int onStartCommand(Intent i, int flags, int id) {
		if (i != null && "STOP".equals(i.getAction())) {
			stopSelf();
			return START_NOT_STICKY;
		}
		if (i != null && "RECALL".equals(i.getAction())) {
			for (Model.Pokemon p : s.model.party)
				s.world.recall(p);
			s.save();
		}
		if (i != null && "SUMMON".equals(i.getAction())) {
			for (Model.Pokemon p : s.model.party)
				s.world.summon(p);
			s.save();
		}
		NotificationManager nm = getSystemService(NotificationManager.class);
		nm.createNotificationChannel(
				new NotificationChannel("mascot", "Mascot Agent 常駐", NotificationManager.IMPORTANCE_LOW));
		PendingIntent open = PendingIntent.getActivity(this, 1,
				new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
				PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
		PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, OverlayService.class).setAction("STOP"),
				PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
		PendingIntent recall = PendingIntent.getService(this, 3,
				new Intent(this, OverlayService.class).setAction("RECALL"),
				PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
		PendingIntent summon = PendingIntent.getService(this, 4,
				new Intent(this, OverlayService.class).setAction("SUMMON"),
				PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
		Notification n = new Notification.Builder(this, "mascot").setSmallIcon(R.drawable.mascot_icon)
				.setContentTitle("Mascot Agent").setContentText("ポケモンが活動中 / オフライン").setContentIntent(open)
				.addAction(0, "呼び出し", summon).addAction(0, "収納", recall).addAction(0, "停止", stop).setOngoing(true)
				.build();
		try {
			startForeground(1, n);
			if (!Settings.canDrawOverlays(this)) {
				stopSelf();
				return START_NOT_STICKY;
			}
		} catch (Exception e) {
			stopSelf();
			return START_NOT_STICKY;
		}
		s.overlay = true;
		s.refresh();
		h.removeCallbacks(loop);
		h.post(loop);
		return START_NOT_STICKY;
	}

	/**
	 * バインド方式のサービスを公開しないため、接続先を返さない。
	 */
	@Override
	public IBinder onBind(Intent i) {
		return null;
	}

	/**
	 * 画面またはサービスの終了時に、予約処理と保持していたリソースを解放する。
	 */
	@Override
	public void onDestroy() {
		h.removeCallbacks(loop);
		clear();
		if (registered)
			unregisterReceiver(screen);
		if (s != null) {
			s.overlay = false;
			s.refresh();
			s.save();
		}
		stopForeground(STOP_FOREGROUND_REMOVE);
		super.onDestroy();
	}

	/**
	 * OSに応じた画面幅を取得し、常駐ウィンドウの配置に使う。
	 */
	int width() {
		if (Build.VERSION.SDK_INT >= 30)
			return wm.getCurrentWindowMetrics().getBounds().width();
		return getResources().getDisplayMetrics().widthPixels;
	}

	/**
	 * OSに応じた画面高さを取得し、常駐ウィンドウの配置に使う。
	 */
	int height() {
		if (Build.VERSION.SDK_INT >= 30)
			return wm.getCurrentWindowMetrics().getBounds().height();
		return getResources().getDisplayMetrics().heightPixels;
	}

	/**
	 * 個体に対応する常駐ウィンドウを取り外し、保持参照を除去する。
	 */
	void remove(World.Actor a) {
		PetView v = views.remove(a);
		if (v != null)
			try {
				wm.removeViewImmediate(v);
			} catch (Exception ignored) {
			}
	}

	/**
	 * 現在管理する常駐ウィンドウをすべて取り外す。
	 */
	void clear() {
		for (World.Actor a : new ArrayList<>(views.keySet()))
			remove(a);
	}

	/**
	 * 個体専用の小さな常駐ウィンドウを描画し、ドラッグと長押しを受け付ける。
	 */
	class PetView extends View {

		final World.Actor a;

		float dx, dy;

		boolean moved;

		final Runnable menu;

		/**
		 * 常駐表示する個体を保持し、長押し時に開くメニューを関連付ける。
		 */
		PetView(World.Actor a) {
			super(OverlayService.this);
			this.a = a;
			this.menu = this::openMenu;
			setContentDescription(a.p.name);
		}

		/**
		 * 独自のタッチ処理から標準のクリック通知へ接続する。
		 */
		@Override
		public boolean performClick() {
			super.performClick();
			return true;
		}

		/**
		 * 移動操作でなければ対象個体のメニューをアプリ画面で開く。
		 */
		void openMenu() {
			if (!moved) {
				try {
					Intent i = new Intent(OverlayService.this, MainActivity.class)
							.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("actor", a.p.id);
					startActivity(i);
				} catch (Exception ignored) {
				}
			}
		}

		/**
		 * 現在の状態を描画する。表示内容に応じた画像や代替描画を選択する。
		 */
		@Override
		protected void onDraw(Canvas c) {
			Art.mascot(c, a, getWidth() / 2f, getHeight() * .8f, getWidth());
		}

		/**
		 * タップ・ドラッグ・長押しを判別し、対象個体の操作へ引き渡す。
		 */
		@Override
		public boolean onTouchEvent(MotionEvent e) {
			switch (e.getActionMasked()) {
				case MotionEvent.ACTION_DOWN :
					dx = e.getRawX();
					dy = e.getRawY();
					moved = false;
					h.postDelayed(menu, 500);
					return true;
				case MotionEvent.ACTION_MOVE :
					if (Math.hypot(e.getRawX() - dx, e.getRawY() - dy) > 12) {
						moved = true;
						h.removeCallbacks(menu);
						if (a.state != World.State.PLANTED && a.state != World.State.HIDDEN
								|| dy - e.getRawY() > getHeight() * .15 && dy < a.y * height() - getHeight() * .2)
							s.world.hold(a, e.getRawX() / width(), e.getRawY() / height());
					}
					return true;
				case MotionEvent.ACTION_UP :
					if (!moved)
						performClick();
					h.removeCallbacks(menu);
					if (moved)
						s.world.drop(a);
					else
						s.world.pet(a);
					s.save();
					return true;
				case MotionEvent.ACTION_CANCEL :
					h.removeCallbacks(menu);
					s.world.drop(a);
					return true;
				default :
					return true;
			}
		}

		/**
		 * 画面から外れたViewの予約処理とドラッグ状態を解除する。
		 */
		@Override
		protected void onDetachedFromWindow() {
			h.removeCallbacks(menu);
			super.onDetachedFromWindow();
		}
	}
}

