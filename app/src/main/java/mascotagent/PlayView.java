package mascotagent;

import java.util.*;

import android.graphics.*;
import android.os.*;
import android.view.*;

/**
 * 専用プレイ画面。実ホームアイコンではなく仮想アイコンを草むらとして扱う。
 */
final class PlayView extends View {

	final MainActivity host;

	final Session s;

	final Paint paint = new Paint();

	World.Actor held;

	float downX, downY;

	boolean dragged, menu;

	long start;

	int ball = -1;

	final Handler h = new Handler(Looper.getMainLooper());

	// hostはコンストラクターで確定するため、遅延呼出し用メソッドを経由する。
	final Runnable longPress = this::openActorMenu;

	/**
	 * 操作の呼出先と共有セッションを保持し、専用プレイ画面の描画を準備する。
	 */
	PlayView(MainActivity a) {
		super(a);
		host = a;
		s = Session.get(a);
		setLayerType(View.LAYER_TYPE_SOFTWARE, null);
		setContentDescription("ポケモンと遊ぶ画面");
	}

	/**
	 * ドラッグされていない個体の長押しメニューを開く。
	 */
	void openActorMenu() {
		if (held != null && !dragged) {
			menu = true;
			host.actorMenu(held);
		}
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
	 * 画面の短辺と表示倍率から、回転後も使えるキャラクターの大きさを求める。
	 */
	float size() {
		return Math.min(getWidth(), getHeight()) * .20f * s.model.size / 100f;
	}

	/**
	 * ロック・画面離脱中に長押しメニューが遅れて開かないようにする。
	 */
	@Override
	protected void onWindowVisibilityChanged(int visibility) {
		super.onWindowVisibilityChanged(visibility);
		if (visibility != VISIBLE) {
			h.removeCallbacks(longPress);
			if (held != null)
				s.world.drop(held);
			held = null;
		} else
			invalidate();
	}

	/**
	 * 現在の状態を描画する。表示内容に応じた画像や代替描画を選択する。
	 */
	@Override
	protected void onDraw(Canvas c) {
		super.onDraw(c);
		int w = getWidth(), ht = getHeight();
		int hour = java.time.LocalTime.now().getHour();
		boolean night = hour < 6 || hour >= 19;
		EnvironmentArt.draw(c, w, ht, s.model);
		for (int i = 0; i < 5; i++) {
			float x = w * (.12f + .18f * i), y = ht * .74f;
			Art.rect(c, x - 18, y - 14, x + 18, y + 13, 0xffd4a24e);
			Art.rect(c, x - 18, y - 9, x + 18, y + 15, 0xffffd985);
		}
		for (World.Actor a : s.world.actors)
			Art.mascot(c, a, (float) (a.x * w), (float) (a.y * ht), size() * (a.flock ? .65f : 1f));
		for (World.Actor a : s.world.actors)
			if (a.state == World.State.HIDDEN) {
				float x = (float) (a.x * w), y = ht * .74f;
				Art.rect(c, x - 18, y - 9, x + 18, y + 15, 0xffffd985);
			}
		if (ball >= 0)
			Art.ball(c, 10, 10, 48, ball);
		if (!s.world.captureMessage.isEmpty()) {
			paint.setColor(0xff283b2d);
			paint.setTextSize(host.dp(16));
			c.drawText(s.world.captureMessage, host.dp(8), host.dp(28), paint);
		}
		if (s.model.debug) {
			paint.setColor(0xff365039);
			paint.setTextSize(22);
			c.drawText("ACTIVE=" + s.world.actors.size() + " FLOCK=" + s.world.flockCount(), 8, ht - 12, paint);
		}
		if (s.playing && s.screenOn && isShown())
			postInvalidateDelayed(s.frameDelay());
	}

	/**
	 * 手前に描画された個体から当たり判定し、群れと捕獲演出中の個体を対象外にする。
	 */
	World.Actor hit(float x, float y) {
		for (int i = s.world.actors.size() - 1; i >= 0; i--) {
			World.Actor a = s.world.actors.get(i);
			if (!a.flock && a.state != World.State.CAPTURE && Math.abs(x - a.x * getWidth()) < size() / 2
					&& y > a.y * getHeight() - size() * .8 && y < a.y * getHeight() + size() * .2)
				return a;
		}
		return null;
	}

	/**
	 * タップ・ドラッグ・長押しを判別し、対象個体の操作へ引き渡す。
	 */
	@Override
	public boolean onTouchEvent(android.view.MotionEvent e) {
		float x = e.getX(), y = e.getY();
		switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN :
				downX = x;
				downY = y;
				held = hit(x, y);
				dragged = false;
				menu = false;
				start = SystemClock.uptimeMillis();
				if (held != null && ball < 0)
					h.postDelayed(longPress, 500);
				return true;
			case MotionEvent.ACTION_MOVE :
				if (Math.hypot(x - downX, y - downY) > 12) {
					dragged = true;
					h.removeCallbacks(longPress);
					if (!menu && held != null && ball < 0) {
						if (held.state != World.State.PLANTED && held.state != World.State.HIDDEN
								|| downY < held.y * getHeight() - size() * .22f) {
							if (downY - y > size() * .13f
									|| held.state != World.State.PLANTED && held.state != World.State.HIDDEN)
								s.world.hold(held, x / getWidth(), y / getHeight());
						}
					}
				}
				return true;
			case MotionEvent.ACTION_UP :
				if (!dragged && !menu)
					performClick();
				h.removeCallbacks(longPress);
				if (!menu) {
					if (ball >= 0) {
						World.Actor target = hit(x, y);
						if (target != null && target.wild) {
							host.capture(target, ball);
							ball = -1;
						}
					} else if (held != null) {
						if (dragged)
							s.world.drop(held);
						else if (held.state == World.State.HIDDEN) {
							held.state = World.State.FLY;
							held.wait = 5;
						} else
							s.world.pet(held);
					} else
						s.world.target(x / getWidth(), y / getHeight());
					s.save();
				}
				held = null;
				return true;
			case MotionEvent.ACTION_CANCEL :
				h.removeCallbacks(longPress);
				if (held != null)
					s.world.drop(held);
				held = null;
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
		h.removeCallbacks(longPress);
		if (held != null)
			s.world.drop(held);
		held = null;
		super.onDetachedFromWindow();
	}
}

