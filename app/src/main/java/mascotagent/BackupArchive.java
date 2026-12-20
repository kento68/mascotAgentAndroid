package mascotagent;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * オフラインZIPバックアップ。固定ファイル名のみ許可し、展開量にも上限を設ける。
 */
final class BackupArchive {

	static final int MAX_ENTRY = 4 * 1024 * 1024, MAX_TOTAL = 32 * 1024 * 1024;

	/**
	 * 共通のZIP操作だけを提供するため、インスタンス生成を禁止する。
	 */
	private BackupArchive() {
	}

	/**
	 * ZIPに含めてよい固定ファイル名を返し、任意のパスの展開を防ぐ。
	 */
	static List<String> names() {
		List<String> result = new ArrayList<>();
		result.add("save.properties");
		for (int i = 0; i < 7; i++)
			result.add("custom-icon-" + i + ".png");
		return result;
	}

	/**
	 * 呼出元が保存済みのセーブと内部コピー画像をまとめる。ストリームも確実に閉じる。
	 */
	static void write(Path directory, OutputStream output) throws IOException {
		if (output == null)
			throw new IOException("保存先を開けません");
		try (ZipOutputStream zip = new ZipOutputStream(output)) {
			for (String name : names()) {
				Path file = directory.resolve(name);
				if (!Files.exists(file))
					continue;
				if (Files.size(file) > MAX_ENTRY)
					throw new IOException("ファイルが大きすぎます");
				zip.putNextEntry(new ZipEntry(name));
				Files.copy(file, zip);
				zip.closeEntry();
			}
		}
	}

	/**
	 * 外部ZIPをファイルシステムへ直接展開せず、検証済みの小さなデータだけを返す。
	 */
	static Map<String, byte[]> read(InputStream input) throws IOException {
		if (input == null)
			throw new IOException("バックアップを開けません");
		Map<String, byte[]> result = new LinkedHashMap<>();
		int total = 0;
		try (ZipInputStream zip = new ZipInputStream(input)) {
			ZipEntry entry;
			byte[] buffer = new byte[8192];
			while ((entry = zip.getNextEntry()) != null) {
				String name = entry.getName();
				if (entry.isDirectory() || !names().contains(name) || result.containsKey(name))
					throw new IOException("未対応または重複した項目: " + name);
				ByteArrayOutputStream data = new ByteArrayOutputStream();
				int length;
				while ((length = zip.read(buffer)) != -1) {
					total += length;
					if (data.size() + length > MAX_ENTRY || total > MAX_TOTAL)
						throw new IOException("バックアップの容量上限を超えています");
					data.write(buffer, 0, length);
				}
				result.put(name, data.toByteArray());
				zip.closeEntry();
			}
		}
		if (!result.containsKey("save.properties"))
			throw new IOException("セーブデータがありません");
		return result;
	}

	/**
	 * 全データの検証後に置換する。書込失敗時は変更前の内容を復元する。
	 */
	static void restore(Path directory, Map<String, byte[]> entries) throws IOException {
		Files.createDirectories(directory);
		Path staging = Files.createTempDirectory(directory, "restore-");
		try {
			for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
				if (!names().contains(entry.getKey()))
					throw new IOException("未対応の項目です");
				Files.write(staging.resolve(entry.getKey()), entry.getValue());
			}
			if (!entries.containsKey("save.properties"))
				throw new IOException("セーブデータがありません");
			new Model(new Random(0)).load(staging.resolve("save.properties"));
			Map<String, byte[]> old = new LinkedHashMap<>();
			for (String name : names()) {
				Path file = directory.resolve(name);
				old.put(name, Files.exists(file) ? Files.readAllBytes(file) : null);
			}
			try {
				// 画像を先に反映し、最後に対応するセーブを確定する。
				List<String> order = names();
				Collections.rotate(order, -1);
				for (String name : order) {
					Path file = directory.resolve(name);
					if (entries.containsKey(name))
						replace(staging.resolve(name), file);
					else
						Files.deleteIfExists(file);
				}
			} catch (IOException failure) {
				for (Map.Entry<String, byte[]> entry : old.entrySet())
					try {
						if (entry.getValue() == null)
							Files.deleteIfExists(directory.resolve(entry.getKey()));
						else
							Files.write(directory.resolve(entry.getKey()), entry.getValue());
					} catch (IOException rollback) {
						failure.addSuppressed(rollback);
					}
				throw failure;
			}
		} finally {
			try (DirectoryStream<Path> files = Files.newDirectoryStream(staging)) {
				for (Path file : files)
					Files.deleteIfExists(file);
			}
			Files.deleteIfExists(staging);
		}
	}

	/**
	 * 可能な場合は不可分な移動でファイルを置換し、未対応環境では通常の置換へ切り替える。
	 */
	private static void replace(Path from, Path to) throws IOException {
		try {
			Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}

