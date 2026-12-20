package mascotagent;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * 保存破損・不正ZIP・長時間イベントを再現する回帰試験。通常の保存先には触れない。
 */
public final class RegressionTest {

	static int count;

	/**
	 * 条件を検証し、失敗時は項目名を付けて試験を中止する。
	 */
	static void check(boolean ok, String label) {
		if (!ok)
			throw new AssertionError(label);
		count++;
		System.out.println("PASS " + label);
	}

	/**
	 * 不正入力が例外で拒否されることを検証する。
	 */
	static void rejects(Attempt attempt, String label) throws Exception {
		boolean rejected = false;
		try {
			attempt.run();
		} catch (IOException | IllegalArgumentException e) {
			rejected = true;
		}
		check(rejected, label);
	}

	/**
	 * 専用の一時データを使って回帰試験を順に実行し、成功件数を出力する。
	 */
	public static void main(String[] args) throws Exception {
		Path dir = Files.createTempDirectory("mascot-regression-");
		try {
			check(InputRules.name("　ＡＢＣ１２３　").equals("ABC123"), "full width normalization");
			check(InputRules.name("田中　 太郎").equals("田中 太郎"), "Japanese name spaces");
			rejects(() -> InputRules.name("　 "), "blank rejected");
			rejects(() -> InputRules.name("＜script＞"), "normalized forbidden characters rejected");
			rejects(() -> InputRules.name("a\nb"), "control characters rejected");
			Model m = new Model(new Random(5));
			m.starter();
			Model.Pokemon p = m.party.get(0);
			m.autonomous = false;
			m.powerSaving = true;
			m.speed = 150;
			m.eventInterval = 300;
			Path file = dir.resolve("save.properties");
			m.save(file);
			Model loaded = new Model(new Random(1));
			loaded.load(file);
			check(!loaded.autonomous && loaded.powerSaving && loaded.speed == 150 && loaded.eventInterval == 300,
					"new settings round trip");
			p.bond = 255;
			p.assign(0, 11);
			p.bond = 0;
			p.assign(0, -1);
			check(p.assign(0, 11), "unlocked move survives removal and bond change");
			m.save(file);
			loaded.load(file);
			check(loaded.party.get(0).isUnlocked(11), "unlocked move persists across reload");
			Path bad = dir.resolve("bad.properties");
			Files.write(bad, new byte[0]);
			rejects(() -> m.load(bad), "empty save rejected");
			check(m.party.get(0) == p, "failed load preserves party");
			Properties props = new Properties();
			try (Reader reader = Files.newBufferedReader(file)) {
				props.load(reader);
			}
			props.setProperty("party.count", "2");
			props.setProperty("party.1.id", p.id);
			try (Writer writer = Files.newBufferedWriter(bad)) {
				props.store(writer, "");
			}
			rejects(() -> m.load(bad), "duplicate individual rejected");
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			BackupArchive.write(dir, bytes);
			Map<String, byte[]> entries = BackupArchive.read(new ByteArrayInputStream(bytes.toByteArray()));
			check(entries.containsKey("save.properties"), "archive contains save");
			Path destination = dir.resolve("restored");
			BackupArchive.restore(destination, entries);
			loaded.load(destination.resolve("save.properties"));
			check(loaded.party.get(0).id.equals(p.id), "archive restores individual identity");
			byte[] before = Files.readAllBytes(destination.resolve("save.properties"));
			Map<String, byte[]> corrupt = new HashMap<>();
			corrupt.put("save.properties", new byte[0]);
			rejects(() -> BackupArchive.restore(destination, corrupt), "invalid backup rejected before replacement");
			check(Arrays.equals(before, Files.readAllBytes(destination.resolve("save.properties"))),
					"restore failure preserves save");
			ByteArrayOutputStream unsafe = new ByteArrayOutputStream();
			try (ZipOutputStream zip = new ZipOutputStream(unsafe)) {
				zip.putNextEntry(new ZipEntry("../escape"));
				zip.write(1);
				zip.closeEntry();
			}
			rejects(() -> BackupArchive.read(new ByteArrayInputStream(unsafe.toByteArray())), "ZIP traversal rejected");
			ByteArrayOutputStream oversized = new ByteArrayOutputStream();
			try (ZipOutputStream zip = new ZipOutputStream(oversized)) {
				zip.putNextEntry(new ZipEntry("save.properties"));
				zip.write(new byte[BackupArchive.MAX_ENTRY + 1]);
				zip.closeEntry();
			}
			rejects(() -> BackupArchive.read(new ByteArrayInputStream(oversized.toByteArray())), "ZIP expansion limit");
			World world = new World(m);
			world.summon(p);
			for (int i = 0; i < 20; i++)
				world.tick(.1);
			World.Actor actor = world.actor(p);
			world.action(actor, World.State.FLY);
			double x = actor.x;
			world.tick(.1);
			check(actor.x == x, "autonomous off stops movement");
			world.target(.8, .3);
			world.tick(.1);
			check(actor.x != x, "manual follow works with autonomous off");
			m.autonomous = true;
			m.events = false;
			world.action(actor, World.State.HIDDEN);
			double y = actor.y;
			world.hold(actor, actor.x, y - .01);
			check(actor.state == World.State.HIDDEN, "short hidden pull resists");
			world.hold(actor, actor.x, y - .1);
			check(actor.state == World.State.HELD, "long hidden pull succeeds");
			world.drop(actor);
			// シミュレーション時間1時間。実時間の電池・メモリ測定とは区別する。
			for (int i = 0; i < 36000; i++) {
				if (i % 600 == 0)
					world.flock(true);
				world.tick(.1);
				checkBounds(world);
			}
			check(world.actors.size() <= 21, "one hour simulated actor bound");
			world.recall(p);
			for (int i = 0; i < 20; i++)
				world.tick(.1);
			long seconds = m.seconds;
			for (int i = 0; i < 100; i++)
				world.tick(.1);
			check(m.seconds == seconds, "stored party does not gain activity time");
			world.spawn(true, false, true);
			World.Actor wild = world.actors.stream().filter(a -> a.wild && !a.flock).findFirst().orElseThrow();
			check(world.beginCapture(wild, 3) && !world.beginCapture(wild, 3),
					"capture animation rejects repeated throw");
			int party = m.party.size(), stock = m.stock[3];
			for (int i = 0; i < 30; i++)
				world.tick(.1);
			check(!world.actors.contains(wild) && m.party.size() == party && m.stock[3] == stock,
					"animated test capture remains isolated");
			System.out.println("ALL PASS: " + count);
		} finally {
			try (java.util.stream.Stream<Path> paths = Files.walk(dir)) {
				for (Path path : paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))
					Files.deleteIfExists(path);
			}
		}
	}

	/**
	 * 長時間更新した個体の座標が有限で、画面内に維持されていることを確認する。
	 */
	static void checkBounds(World world) {
		for (World.Actor actor : world.actors)
			if (!actor.flock && (!Double.isFinite(actor.x) || actor.x < 0 || actor.x > 1 || actor.y < 0 || actor.y > 1))
				throw new AssertionError("actor out of bounds");
	}

	/**
	 * 関連する状態と処理をまとめて管理する。
	 */
	interface Attempt {

		/**
		 * 予約された更新を実行する。活動状態に応じて次の処理を予約する。
		 */
		void run() throws Exception;
	}
}

