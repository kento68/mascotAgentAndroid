package mascotagent;

import java.io.*;
import java.util.*;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.*;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.util.AtomicFile;

/**
 * 選択した画像を端末内部にPNGとして保持。表示用アイコンのみ変更する。
 */
final class IconStore {

	static final int LAUNCHER = 6;

	private static final String SHORTCUT_ID = "mascot-custom-icon";

	private final Context context;

	private final Bitmap[] cache = new Bitmap[7];

	private final boolean[] loaded = new boolean[7];

	/**
	 * 画面の寿命に依存しないApplication Contextを保持し、内部画像を管理する。
	 */
	IconStore(Context c) {
		context = c.getApplicationContext();
	}

	/**
	 * 復元後は以前の画像参照を破棄し、新しい内部ファイルを読み直す。
	 */
	void invalidate() {
		Arrays.fill(cache, null);
		Arrays.fill(loaded, false);
	}

	/**
	 * 復元対象が512px以下の読み取り可能なPNGか確認してから本体データを変更する。
	 */
	static void validateBackup(Map<String, byte[]> entries) throws IOException {
		for (Map.Entry<String, byte[]> entry : entries.entrySet())
			if (entry.getKey().endsWith(".png")) {
				byte[] bytes = entry.getValue();
				BitmapFactory.Options options = new BitmapFactory.Options();
				options.inJustDecodeBounds = true;
				BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
				if (options.outWidth < 1 || options.outHeight < 1 || options.outWidth > 512 || options.outHeight > 512
						|| !"image/png".equals(options.outMimeType))
					throw new IOException("バックアップ画像が不正です");
				Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
				if (bitmap == null)
					throw new IOException("画像を復元できません");
				bitmap.recycle();
			}
	}

	/**
	 * 有効な画像キーを検証し、内部ストレージの専用保存先を返す。
	 */
	private File file(int key) {
		if (key < 0 || key >= cache.length)
			throw new IllegalArgumentException("icon key");
		return new File(context.getFilesDir(), "custom-icon-" + key + ".png");
	}

	/**
	 * 画像を必要になった時点で読み込み、同じ画像の繰り返しデコードを避ける。
	 */
	Bitmap get(int key) {
		if (!loaded[key]) {
			cache[key] = BitmapFactory.decodeFile(file(key).getPath());
			loaded[key] = true;
		}
		return cache[key];
	}

	/**
	 * 指定枠の内部画像を削除し、キャッシュを標準表示へ戻す。
	 */
	void reset(int key) {
		new AtomicFile(file(key)).delete();
		cache[key] = null;
		loaded[key] = true;
	}

	/**
	 * 選択画像を間引いて読み込み、縦横比と透過を維持した内部PNGへ保存する。
	 */
	void importImage(int key, Uri uri) throws IOException {
		BitmapFactory.Options opt = new BitmapFactory.Options();
		opt.inJustDecodeBounds = true;
		try (InputStream in = context.getContentResolver().openInputStream(uri)) {
			if (in == null)
				throw new IOException("画像を開けません");
			BitmapFactory.decodeStream(in, null, opt);
		}
		if (opt.outWidth <= 0 || opt.outHeight <= 0)
			throw new IOException("対応する画像ではありません");
		if (!Arrays.asList("image/png", "image/jpeg", "image/webp").contains(opt.outMimeType))
			throw new IOException("PNG・JPEG・WebPを選択してください");
		int sample = 1;
		while (Math.max(opt.outWidth, opt.outHeight) / sample > 1024)
			sample *= 2;
		opt.inJustDecodeBounds = false;
		opt.inSampleSize = sample;
		opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
		Bitmap src;
		try (InputStream in = context.getContentResolver().openInputStream(uri)) {
			if (in == null)
				throw new IOException("画像を開けません");
			src = BitmapFactory.decodeStream(in, null, opt);
		}
		if (src == null)
			throw new IOException("画像を読み込めません");
		float ratio = Math.min(1f, 512f / Math.max(src.getWidth(), src.getHeight()));
		Bitmap dst = Bitmap.createScaledBitmap(src, Math.max(1, Math.round(src.getWidth() * ratio)),
				Math.max(1, Math.round(src.getHeight() * ratio)), true);
		AtomicFile target = new AtomicFile(file(key));
		FileOutputStream out = target.startWrite();
		try {
			if (!dst.compress(Bitmap.CompressFormat.PNG, 100, out))
				throw new IOException("PNG保存失敗");
			target.finishWrite(out);
		} catch (Exception e) {
			target.failWrite(out);
			throw new IOException(e);
		}
		cache[key] = dst;
		loaded[key] = true;
		if (src != dst)
			src.recycle();
	}

	/**
	 * 縦横比を維持し、透明背景の中央に画像を描く。
	 */
	static void draw(Canvas c, Bitmap b, float width, float height) {
		float scale = Math.min(width / b.getWidth(), height / b.getHeight());
		float w = b.getWidth() * scale, h = b.getHeight() * scale;
		Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
		c.drawBitmap(b, null, new RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2), p);
	}

	/**
	 * 現在のホーム用画像から、同一IDの固定ショートカット情報を作成する。
	 */
	ShortcutInfo shortcut() {
		Bitmap b = get(LAUNCHER);
		Icon icon;
		if (b == null)
			icon = Icon.createWithResource(context, R.drawable.mascot_icon);
		else {
			Bitmap square = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
			draw(new Canvas(square), b, 192, 192);
			icon = Icon.createWithBitmap(square);
		}
		return new ShortcutInfo.Builder(context, SHORTCUT_ID).setShortLabel("Mascot Agent").setIcon(icon)
				.setIntent(new Intent(Intent.ACTION_VIEW).setClass(context, MainActivity.class)).build();
	}

	/**
	 * 対応ホームアプリへショートカット追加を依頼する。OS側の承認操作は省略しない。
	 */
	boolean pin() {
		ShortcutManager sm = context.getSystemService(ShortcutManager.class);
		return sm != null && sm.isRequestPinShortcutSupported() && sm.requestPinShortcut(shortcut(), null);
	}

	/**
	 * 既存の同一IDがある場合だけ画像を更新し、重複追加を避ける。
	 */
	boolean updatePinned() {
		ShortcutManager sm = context.getSystemService(ShortcutManager.class);
		if (sm == null)
			return false;
		for (ShortcutInfo info : sm.getPinnedShortcuts())
			if (SHORTCUT_ID.equals(info.getId()))
				return sm.updateShortcuts(Collections.singletonList(shortcut()));
		return false;
	}
}

