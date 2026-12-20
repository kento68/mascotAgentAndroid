package mascotagent;

import android.content.res.Resources;
import android.graphics.*;

/**
 * 同梱画像とローカルの代替ドット風描画。実行時のネットワーク・外部画像不要。
 */
final class Art {

	static final Paint p = new Paint();

	// 通常色・色違いを別画像で保持し、毎フレームの画像読込を避ける。
	private static Bitmap hoppip, hoppipShiny;

	/**
	 * 同梱したハネッコ画像を初回だけ読み込む。Activity自体は保持しない。
	 */
	static void load(Resources resources) {
		if (hoppip == null) {
			hoppip = BitmapFactory.decodeResource(resources, R.drawable.hoppip);
			hoppipShiny = BitmapFactory.decodeResource(resources, R.drawable.hoppip_shiny);
		}
	}

	/**
	 * 描画用の色文字列をAndroidの色値へ変換する。
	 */
	static int c(String s) {
		return Color.parseColor(s);
	}

	/**
	 * 共通Paintの色・描画方式を設定し、直前の描画状態が残らないようにする。
	 */
	static void color(int n) {
		p.setColor(n);
		p.setAntiAlias(false);
		p.setStyle(Paint.Style.FILL);
	}

	/**
	 * 指定範囲へ単色の楕円を描画する。
	 */
	static void oval(Canvas a, float l, float t, float r, float b, int col) {
		color(col);
		a.drawOval(l, t, r, b, p);
	}

	/**
	 * 指定範囲へ単色の矩形を描画する。
	 */
	static void rect(Canvas a, float l, float t, float r, float b, int col) {
		color(col);
		a.drawRect(l, t, r, b, p);
	}

	/**
	 * 指定された頂点列からキャラクター部位などの多角形を描画する。
	 */
	static void poly(Canvas a, int col, float... xy) {
		Path path = new Path();
		path.moveTo(xy[0], xy[1]);
		for (int i = 2; i < xy.length; i += 2)
			path.lineTo(xy[i], xy[i + 1]);
		path.close();
		color(col);
		a.drawPath(path, p);
	}

	/**
	 * ボールの種類に対応した色を選び、基準サイズから拡大縮小して描画する。
	 */
	static void ball(Canvas a, float x, float y, float size, int kind) {
		a.save();
		a.translate(x, y);
		a.scale(size / 64, size / 64);
		int[] cols = {0xffd64444, 0xff487aca, 0xff343641, 0xff9467bc, 0xff64b16a, 0xff33343b, 0xffeeeeee, 0xffe8a3b7};
		oval(a, 4, 4, 60, 60, 0xff303338);
		oval(a, 7, 7, 57, 57, Color.WHITE);
		color(cols[Math.max(0, Math.min(kind, 7))]);
		a.drawArc(7, 7, 57, 57, 180, 180, true, p);
		rect(a, 5, 29, 59, 35, 0xff303338);
		oval(a, 22, 22, 42, 42, 0xff303338);
		oval(a, 27, 27, 37, 37, Color.WHITE);
		a.restore();
	}

	/**
	 * 種別・色違い・行動状態に応じた同梱画像または代替キャラクターと演出を描画する。
	 */
	static void mascot(Canvas a, World.Actor o, float x, float y, float size) {
		a.save();
		a.translate(x - size / 2, y - size * .8f);
		a.scale(size / 64, size / 64);
		if (o.state == World.State.CAPTURE) {
			float shake = o.wait > 0.4 ? (float) Math.sin((2.8 - o.wait) * Math.PI * 3) * 4 : 0;
			ball(a, 12 + shake, 16, 40, o.captureBall);
			a.restore();
			return;
		}
		if (o.state == World.State.BALL_IN || o.state == World.State.BALL_OUT) {
			ball(a, 12, 16, 40, o.p.ball);
			a.restore();
			return;
		}
		boolean planted = o.state == World.State.PLANTED || o.state == World.State.HIDDEN,
				sleep = o.state == World.State.SLEEP,
				fly = o.state == World.State.FLY || o.state == World.State.FOLLOW || o.state == World.State.FLOCK;
		a.save();
		a.clipRect(0, 0, 64, 64);
		if (planted)
			a.translate(0, 22);
		else if (fly)
			a.translate(0, (float) Math.sin(o.age * 5) * 2);
		Bitmap character = o.p.shiny ? hoppipShiny : hoppip;
		if (o.p.species == 0 && character != null) {
			// 既存の飛行・地中移動・捕獲演出を保ち、ハネッコの外見だけを画像へ差し替える。
			drawHoppip(a, character, o);
		} else {
			int edge = 0xff483039, green = 0xff68ad43, body = o.p.species == 0
					? (o.p.shiny ? 0xff91be43 : 0xffe97d9a)
					: o.p.species == 1 ? (o.p.shiny ? 0xffef8ba1 : 0xff76b853) : (o.p.shiny ? 0xffe992b4 : 0xff6c9bc8);
			if (o.p.species == 0) {
				float spread = fly ? (float) (7 + 17 * Math.abs(Math.cos(o.angle))) : 20;
				poly(a, green, 32, 32, 27, 21, 32 - spread, 14, 32 - spread, 5, 24, 11, 32, 25);
				poly(a, green, 32, 32, 36, 20, 32 + spread, 9, 32 + spread, 3, 43, 5, 35, 24);
				rect(a, 30, 22, 34, 34, 0xff367033);
			} else if (o.p.species == 1) {
				rect(a, 30, 16, 34, 32, 0xff367033);
				for (int i = 0; i < 6; i++) {
					double t = i * Math.PI / 3 + (fly ? o.angle : 0);
					float px = 32 + (float) Math.cos(t) * 11, py = 16 + (float) Math.sin(t) * 9;
					oval(a, px - 6, py - 6, px + 6, py + 6, 0xfff4d34d);
				}
				oval(a, 27, 11, 37, 21, 0xffbb8536);
			} else {
				oval(a, 20, 1, 45, 25, 0xfff5f2dd);
				oval(a, 1, 30, 22, 50, 0xfff5f2dd);
				oval(a, 43, 30, 63, 50, 0xfff5f2dd);
			}
			oval(a, 12, 29, 52, 60, edge);
			oval(a, 15, 30, 49, 57, body);
			poly(a, body, 15, 40, 8, 45, 9, 49, 17, 47);
			poly(a, body, 48, 40, 55, 45, 54, 49, 46, 47);
			poly(a, body, 20, 53, 16, 60, 23, 60, 28, 55);
			poly(a, body, 39, 54, 37, 60, 45, 60, 47, 54);
			rect(a, 21, 33, 29, 36, 0x66ffffff);
			rect(a, 23, 41, 27, sleep ? 42 : 47, edge);
			rect(a, 38, 41, 42, sleep ? 42 : 47, edge);
			rect(a, 30, 49, 35, 51, edge);
		}
		a.restore();
		if (planted) {
			oval(a, 6, 54, 58, 63, 0xff765139);
			oval(a, 10, 54, 54, 59, 0xffae8251);
		}
		if (o.state == World.State.MOVE) {
			for (int i = 0; i < 7; i++) {
				double t = o.age * 4 + i * .9;
				float xx = 32 + (float) Math.cos(t) * 28, yy = 34 + (float) Math.sin(t) * 24;
				rect(a, xx - 2, yy - 2, xx + 2, yy + 2, 0xffe8d96b);
			}
		}
		a.restore();
	}

	/**
	 * 画像を破壊せず、行動に応じた呼吸・傾き・跳躍を描画する。 座標や当たり判定はWorldのままとし、表示変形だけを基準枠の内側に収める。
	 */
	private static void drawHoppip(Canvas canvas, Bitmap image, World.Actor actor) {
		double phase = actor.age;
		boolean sleeping = actor.state == World.State.SLEEP;
		boolean held = actor.state == World.State.HELD;
		boolean happy = actor.happy > 0 && !sleeping && !held;
		float rotation = (float) Math.sin(phase * 2) * 2;
		float bounce = 0;
		float breath = (float) Math.sin(phase * (sleeping ? 1.8 : 2.8)) * .018f;
		if (held) {
			rotation = (float) Math.sin(phase * 12) * 9;
		} else if (happy || actor.state == World.State.MOVE) {
			bounce = -(float) Math.abs(Math.sin(phase * 9)) * 5;
			rotation = (float) Math.sin(phase * 9) * 5;
		} else if (actor.state == World.State.WALK) {
			bounce = -(float) Math.abs(Math.sin(phase * 10)) * 2;
			rotation = (float) Math.sin(phase * 10) * 7;
		} else if (actor.state == World.State.FLY || actor.state == World.State.FOLLOW
				|| actor.state == World.State.FLOCK) {
			rotation = (float) Math.sin(phase * 4) * 6;
		} else if (sleeping) {
			rotation = -9;
		}
		canvas.save();
		canvas.translate(0, bounce);
		canvas.rotate(rotation, 32, 40);
		canvas.scale(.9f - breath, .9f + breath, 32, 40);
		IconStore.draw(canvas, image, 64, 64);
		canvas.restore();
		// 表情画像とは区別し、状態が伝わる補助記号を体の変形後に重ねる。
		Paint cue = new Paint(Paint.ANTI_ALIAS_FLAG);
		cue.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
		cue.setTextSize(10);
		cue.setColor(sleeping ? 0xff546580 : held ? 0xffa45d24 : 0xffd95e8b);
		if (sleeping)
			canvas.drawText("z Z", 42, 20 - (float) (phase % 2) * 3, cue);
		else if (held)
			canvas.drawText("!", 51, 22, cue);
		else if (happy)
			canvas.drawText("\u2665", 47, 20 - (float) ((1.8 - actor.happy) * 4), cue);
	}
}

