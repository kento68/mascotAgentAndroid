package mascotagent;

import java.io.*;
import java.nio.file.*;
import java.util.*;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;

/**
 * 外部テストライブラリを使わない実機スモーク試験。専用のテスト端末で実行する。
 */
public final class SmokeInstrumentation extends Instrumentation {

	/**
	 * Instrumentationの起動引数を受け取り、専用スレッドでAndroid実行試験を開始する。
	 */
	@Override
	public void onCreate(Bundle arguments) {
		super.onCreate(arguments);
		start();
	}

	/**
	 * Android上で画面操作と画像復元を実行し、Instrumentation形式で成否を報告する。
	 */
	@Override
	public void onStart() {
		Bundle status = new Bundle();
		status.putString("class", getClass().getName());
		status.putString("test", "offlineUiAndBackup");
		status.putInt("numtests", 1);
		status.putInt("current", 1);
		sendStatus(1, status);
		Bundle result = new Bundle();
		try {
			MainActivity activity = (MainActivity) startActivitySync(
					new Intent(getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
			waitForIdleSync();
			onUi(() -> {
				require(activity.page.equals("settings"), "起動時の設定画面");
				require(activity
						.checkSelfPermission("android.permission.INTERNET") != PackageManager.PERMISSION_GRANTED,
						"通信権限なし");
				activity.m.starter();
				Model.Pokemon p = activity.m.party.get(0);
				activity.w.summon(p);
				activity.showPlay();
				require(activity.play != null, "プレイ画面");
				activity.w.tick(.1);
				require(activity.w.actor(p) != null, "呼び出し");
				activity.roster(false);
				require(activity.page.equals("party"), "手持ち画面");
				activity.dex();
				require(activity.page.equals("dex"), "図鑑画面");
				activity.showPlay();
			});
			waitForIdleSync();
			// BitmapとContentResolverを実際のAndroidランタイム上で通す。
			onUi(() -> {
				try {
					File source = new File(activity.getCacheDir(), "test-icon.png");
					Bitmap bitmap = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888);
					bitmap.eraseColor(0x8068ad43);
					try (OutputStream out = new FileOutputStream(source)) {
						bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
					}
					bitmap.recycle();
					activity.s.icons.importImage(0, Uri.fromFile(source));
					Bitmap icon = activity.s.icons.get(0);
					require(icon.getWidth() == 512 && icon.getHeight() == 256, "画像512px・比率保持");
					require(source.delete(), "元画像を削除");
					require(activity.s.icons.get(0) != null, "内部コピー保持");
					activity.s.save();
					ByteArrayOutputStream archive = new ByteArrayOutputStream();
					BackupArchive.write(activity.s.file.getParent(), archive);
					Map<String, byte[]> entries = BackupArchive.read(new ByteArrayInputStream(archive.toByteArray()));
					IconStore.validateBackup(entries);
					require(entries.containsKey("custom-icon-0.png"), "画像込みバックアップ");
					BackupArchive.restore(activity.s.file.getParent(), entries);
					activity.s.icons.invalidate();
					require(activity.s.icons.get(0) != null, "画像復元");
					activity.s.icons.reset(0);
					require(activity.s.icons.get(0) == null, "標準画像に復帰");
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
			onUi(() -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
			waitForIdleSync();
			Bitmap screenshot = getUiAutomation().takeScreenshot();
			if (screenshot != null) {
				try (OutputStream out = new FileOutputStream(
						new File(getTargetContext().getExternalFilesDir(null), "smoke.png"))) {
					screenshot.compress(Bitmap.CompressFormat.PNG, 100, out);
				}
				screenshot.recycle();
			}
			status.putString("stream", "PASS: 起動・設定・プレイ・手持ち・図鑑・画像縮小・内部コピー・画像込み復元。回転要求実行。\n");
			sendStatus(0, status);
			result.putString("stream", "OK (1 instrumentation scenario)\n");
			finish(Activity.RESULT_OK, result);
		} catch (Throwable error) {
			status.putString("stack", android.util.Log.getStackTraceString(error));
			status.putString("stream", error.toString());
			sendStatus(-2, status);
			result.putString("stream", "FAIL: " + error);
			finish(Activity.RESULT_CANCELED, result);
		}
	}

	/**
	 * 画面操作をメインスレッドで実行し、失敗は試験スレッドへ伝える。
	 */
	void onUi(Runnable action) {
		final Throwable[] failure = new Throwable[1];
		runOnMainSync(() -> {
			try {
				action.run();
			} catch (Throwable error) {
				failure[0] = error;
			}
		});
		if (failure[0] != null)
			throw new AssertionError(failure[0]);
	}

	/**
	 * Androidで確認した条件が満たされなければ、項目名付きの失敗を通知する。
	 */
	static void require(boolean condition, String label) {
		if (!condition)
			throw new AssertionError(label);
	}
}

