package mascotlauncher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Eclipseの「Javaアプリケーションとして実行」からAndroidのビルドと起動を行う入口。
 * Android本体とはソースフォルダーを分け、EclipseのJavaビルダーにAndroid APIを渡さない。
 */
public final class EclipseLauncher {

	private EclipseLauncher() {
	}

	/**
	 * 作業フォルダーを確認し、起動スクリプトの出力をEclipseコンソールへ引き継ぐ。
	 *
	 * @param args 空欄なら起動、--checkなら環境確認、--buildならAPK生成のみ
	 * @throws IOException 起動スクリプトを開始できない場合
	 * @throws InterruptedException Eclipseから処理が中断された場合
	 */
	public static void main(String[] args) throws IOException, InterruptedException {
		Path project = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
		Path script = project.resolve("scripts/run-eclipse.ps1");
		if (!Files.isRegularFile(script)) {
			throw new IOException("プロジェクトを作業フォルダーに指定してください: " + project);
		}
		String action = "Run";
		if (args.length > 0) {
			action = switch (args[0]) {
				case "--check" -> "Check";
				case "--build" -> "Build";
				default -> throw new IllegalArgumentException("指定できる引数は --check または --build です");
			};
		}
		List<String> command = new ArrayList<>(List.of("powershell.exe", "-NoProfile", "-ExecutionPolicy",
				"Bypass", "-File", script.toString(), "-Action", action));
		ProcessBuilder builder = new ProcessBuilder(command).directory(project.toFile()).inheritIO();
		builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
		Process process = builder.start();
		// Eclipseで停止した際、ビルドや端末待機の補助プロセスだけを終了する。
		// 起動済みのAndroid端末・エミュレーターは、データ保護のため終了させない。
		Thread shutdown = new Thread(() -> {
			process.descendants().filter(handle -> handle.info().command().map(commandPath -> {
				String executable = commandPath.toLowerCase(Locale.ROOT);
				return !executable.contains("emulator") && !executable.contains("qemu")
						&& !executable.endsWith("adb.exe");
			}).orElse(false)).forEach(ProcessHandle::destroy);
			process.destroy();
		}, "mascot-launcher-stop");
		Runtime.getRuntime().addShutdownHook(shutdown);
		try {
			int result = process.waitFor();
			if (result != 0) {
				throw new IOException("Android起動処理が失敗しました。上のコンソール出力を確認してください（終了コード " + result + "）。");
			}
		} finally {
			Runtime.getRuntime().removeShutdownHook(shutdown);
		}
	}
}
