package mascotagent;

import java.util.Random;

import android.graphics.*;
import android.os.*;
import android.service.wallpaper.WallpaperService;
import android.view.*;

/**
 * 省電力の非対話ライブ壁紙。手持ちのセーブから見た目だけを再現する。
 */
public final class MascotWallpaper extends WallpaperService {

	/**
	 * ライブ壁紙の表示・停止を管理するエンジンを作成する。
	 */
	@Override
	public Engine onCreateEngine() {
		return new Scene();
	}

	/**
	 * 壁紙の表示状態に合わせて描画予約を開始・停止する。
	 */
	class Scene extends Engine {

		final Handler h = new Handler(Looper.getMainLooper());

		boolean visible;

		double time;

		int w, ht;

		final Model m = new Model(new Random());

		final Runnable loop = () -> draw();

		/**
		 * 画面またはサービスの終了時に、予約処理と保持していたリソースを解放する。
		 */
		@Override
		public void onDestroy() {
			visible = false;
			h.removeCallbacks(loop);
			super.onDestroy();
		}

		/**
		 * 壁紙が見える間だけ描画し、再表示時に最新の保存状態を読み込む。
		 */
		@Override
		public void onVisibilityChanged(boolean v) {
			visible = v;
			h.removeCallbacks(loop);
			if (v) {
				try {
					m.load(getFilesDir().toPath().resolve("save.properties"));
				} catch (Exception ignored) {
				}
				draw();
			}
		}

		/**
		 * 描画面のサイズ変更を反映し、表示中なら新しい大きさで描き直す。
		 */
		@Override
		public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
			super.onSurfaceChanged(holder, format, width, height);
			w = width;
			ht = height;
			if (visible)
				draw();
		}

		/**
		 * 描画面が破棄された後に描画予約が残らないよう停止する。
		 */
		@Override
		public void onSurfaceDestroyed(SurfaceHolder holder) {
			visible = false;
			h.removeCallbacks(loop);
			super.onSurfaceDestroyed(holder);
		}

		/**
		 * 表示中の壁紙を描き直す。Canvasを確実に返却して次の描画を予約する。
		 */
		void draw() {
			h.removeCallbacks(loop);
			if (!visible)
				return;
			Canvas c = null;
			try {
				c = getSurfaceHolder().lockCanvas();
				if (c != null) {
					w = c.getWidth();
					ht = c.getHeight();
					EnvironmentArt.draw(c, w, ht, m);
					int i = 0;
					for (Model.Pokemon p : m.party) {
						if (!p.out || !m.enabled[p.species])
							continue;
						World.Actor a = new World.Actor(p, false, false, 0, 0, World.State.FLY);
						a.age = time;
						a.angle = time * 13;
						float x = (float) (w * (.5 + .37 * Math.sin(time * .35 + i * 1.6))),
								y = (float) (ht * (.55 + .15 * Math.cos(time * .7 + i)));
						Art.mascot(c, a, x, y, Math.min(w, ht) * .16f * m.size / 100);
						i++;
					}
					time += .1;
				}
			} catch (Exception ignored) {
			} finally {
				if (c != null)
					try {
						getSurfaceHolder().unlockCanvasAndPost(c);
					} catch (Exception ignored) {
					}
			}
			if (visible)
				h.postDelayed(loop, 100);
		}
	}
}

