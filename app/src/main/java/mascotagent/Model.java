package mascotagent;

import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

/**
 * 共通の個体・手持ち・技・保存データ。UI/Windowsから独立。
 */
final class Model {

	/**
	 * 手持ち上限と、成長に使用するなつき度の上限。
	 */
	static final int MAX_PARTY = 6, MAX_BOND = 255;

	/**
	 * 保存データの種別番号に対応する名称。互換性維持のため既存番号は変更しない。
	 */
	static final String[] NAMES = {"ハネッコ", "ポポッコ", "ワタッコ"};

	/**
	 * 個体作成時に抽選する性格の候補。
	 */
	static final String[] NATURES = {"のんき", "おくびょう", "ようき", "おだやか", "やんちゃ"};

	/**
	 * 個体作成時に割り当てる特性の候補。
	 */
	static final String[] ABILITIES = {"ようりょくそ", "リーフガード", "すりぬけ"};

	/**
	 * 保存するボール番号と、画面に表示するボール名の対応。
	 */
	static final String[] BALLS = {"モンスターボール", "スーパーボール", "ハイパーボール", "マスターボール", "フレンドボール", "ゴージャスボール", "プレミアボール",
			"ヒールボール"};

	/**
	 * 持ち物メニューで選択できる項目。
	 */
	static final String[] ITEMS = {"なし", "オレンのみ", "モモンのみ", "フレンドボール", "リボン"};

	// SVと旧世代の習得技を採用。世代はMove.source()、出典URLはSOURCES.txtを参照。
	// なつき度の閾値・遊びの効果はアプリ独自。
	static final Move[] MOVES = {new Move("はねる", "ノーマル", 0), new Move("たいあたり", "ノーマル", 20),
			new Move("しっぽをふる", "ノーマル", 40), new Move("すいとる", "くさ", 50), new Move("ようせいのかぜ", "フェアリー", 70),
			new Move("ねむりごな", "くさ", 90), new Move("しびれごな", "くさ", 110), new Move("タネマシンガン", "くさ", 130),
			new Move("こうごうせい", "くさ", 150), new Move("やどりぎのタネ", "くさ", 170), new Move("おんがえし", "ノーマル", 190),
			new Move("あまいかおり", "ノーマル", 210)};

	/**
	 * 手持ちとボックスの個体。表示中の個体はWorld側で別に管理する。
	 */
	final ArrayList<Pokemon> party = new ArrayList<>(), box = new ArrayList<>();

	/**
	 * 種別と通常色・色違い別の発見数および捕獲数。
	 */
	final int[][] seen = new int[3][2], caught = new int[3][2];

	/**
	 * 冒険の記録。保存量が増え続けないよう追加時に件数を制限する。
	 */
	final ArrayList<String> log = new ArrayList<>();

	final Random random;

	String trainer = "TRAINER", weather = "自動";

	boolean clickFollow = true, events = true, debug = false, focus = false, sound = true, autoStart = false,
			idleMode = false;

	// 通常の行動と描画頻度を分離し、省電力でも操作できるようにする。
	boolean autonomous = true, powerSaving = false, vibration = true;

	int speed = 100, volume = 50, eventInterval = 60;

	int size = 100, berries = 10;

	long repelUntil, seconds, berryReady;

	int flockPercent = 3, wildPercent = 15, hiddenPercent = 12, shinyPercent = 2;

	/**
	 * ボール番号ごとの所持数。捕獲判定時に消費する。
	 */
	int[] stock = {30, 10, 10, 1, 5, 5, 5, 5};

	/**
	 * 種別ごとの表示許可。個体の呼び出し状態と併せて判定する。
	 */
	final boolean[] enabled = {false, false, false};

	/**
	 * 個体生成と捕獲判定で使用する乱数生成器を受け取る。
	 */
	Model(Random random) {
		this.random = random;
	}

	/**
	 * 現在のトレーナー情報を付けた個体を作成する。登録先への追加は呼出元が行う。
	 */
	Pokemon newPokemon(int species, boolean shiny, boolean test) {
		return new Pokemon(species, shiny, test, trainer, random);
	}

	/**
	 * 保存に手持ちもボックスもない場合に、最初の個体を用意する。
	 */
	void starter() {
		if (party.isEmpty() && box.isEmpty()) {
			Pokemon p = newPokemon(0, false, false);
			party.add(p);
			seen[0][0] = caught[0][0] = 1;
		}
	}

	/**
	 * 時刻付きの記録を先頭へ追加し、最大300件に制限する。
	 */
	void note(String s) {
		log.add(0, LocalDateTime.now().withNano(0) + "  " + s);
		while (log.size() > 300)
			log.remove(log.size() - 1);
	}

	/**
	 * 通常の野生発見だけを図鑑と冒険の記録へ反映する。
	 */
	void discover(int species, boolean shiny, boolean test) {
		if (!test) {
			seen[species][shiny ? 1 : 0]++;
			note(NAMES[species] + (shiny ? " 色違い" : "") + " を発見");
		}
	}

	/**
	 * 所持数と捕獲率を判定し、成功個体を手持ちまたはボックスへ登録する。試験個体は記録しない。
	 */
	boolean capture(Pokemon p, int ball) {
		if (party.contains(p) || box.contains(p))
			return false;
		if (ball < 0 || ball >= BALLS.length)
			return false;
		if (!p.test) {
			if (stock[ball] <= 0)
				return false;
			stock[ball]--;
			double[] rate = {.45, .65, .82, 1, .55, .55, .45, .55};
			if (random.nextDouble() >= rate[ball])
				return false;
		}
		p.ball = ball;
		p.bond = ball == 4 ? 150 : 20;
		if (p.test)
			return true;
		p.out = false;
		if (party.size() < MAX_PARTY)
			party.add(p);
		else
			box.add(p);
		if (!p.test) {
			caught[p.species][p.shiny ? 1 : 0]++;
			note(p + " を捕獲");
		}
		return true;
	}

	/**
	 * 手持ちの個体を収納状態にしてボックスへ移す。
	 */
	boolean store(Pokemon p) {
		if (!party.remove(p))
			return false;
		p.out = false;
		box.add(p);
		return true;
	}

	/**
	 * 手持ち上限を確認し、ボックスの個体を手持ちへ移す。
	 */
	boolean withdraw(Pokemon p) {
		if (party.size() >= MAX_PARTY || !box.remove(p))
			return false;
		party.add(p);
		return true;
	}

	/**
	 * 所属と進化条件を確認し、個体ID・技・色違いを保持して種別と図鑑を更新する。
	 */
	boolean evolve(Pokemon p) {
		if (p == null || (!p.test && !party.contains(p) && !box.contains(p)))
			return false;
		if (p.species >= 2 || p.bond < (p.species == 0 ? 150 : 230))
			return false;
		int old = p.species++;
		if (p.name.equals(NAMES[old]))
			p.name = NAMES[p.species];
		if (!p.test) {
			discover(p.species, p.shiny, false);
			caught[p.species][p.shiny ? 1 : 0]++;
			note(p + " に進化");
		}
		return true;
	}

	/**
	 * 個体を手持ち・ボックスから外し、通常個体の場合だけ記録を残す。
	 */
	void release(Pokemon p) {
		party.remove(p);
		box.remove(p);
		p.out = false;
		if (!p.test)
			note(p + " を野生に戻した");
	}

	/**
	 * 保存された整数を許容範囲へ補正する。不正な形式は既定値として扱う。
	 */
	static int number(Properties s, String k, int def, int min, int max) {
		try {
			return Math.max(min, Math.min(max, Integer.parseInt(s.getProperty(k))));
		} catch (Exception e) {
			return def;
		}
	}

	/**
	 * 保存された非負の長整数を読み込む。不正値や未設定は0として扱う。
	 */
	static long lng(Properties s, String k) {
		try {
			return Math.max(0, Long.parseLong(s.getProperty(k, "0")));
		} catch (Exception e) {
			return 0;
		}
	}

	/**
	 * 保存された真偽値を読み込み、未設定の場合は既定値を使用する。
	 */
	static boolean bool(Properties s, String k, boolean def) {
		return Boolean.parseBoolean(s.getProperty(k, Boolean.toString(def)));
	}

	/**
	 * 個体の情報を指定キー配下へ書き出し、技の解禁記録も含める。
	 */
	private void saveP(Properties s, String k, Pokemon p) {
		p.unlock();
		s.setProperty(k + "unlockedMask", "" + p.unlockedMask);
		s.setProperty(k + "id", p.id);
		s.setProperty(k + "x", Double.toString(p.x));
		s.setProperty(k + "y", Double.toString(p.y));
		s.setProperty(k + "species", "" + p.species);
		s.setProperty(k + "bond", "" + p.bond);
		s.setProperty(k + "shiny", "" + p.shiny);
		s.setProperty(k + "out", "" + p.out);
		s.setProperty(k + "favorite", "" + p.favorite);
		s.setProperty(k + "ball", "" + p.ball);
		s.setProperty(k + "name", p.name);
		s.setProperty(k + "sex", p.sex);
		s.setProperty(k + "nature", p.nature);
		s.setProperty(k + "ability", p.ability);
		s.setProperty(k + "owner", p.owner);
		s.setProperty(k + "date", p.date);
		s.setProperty(k + "place", p.place);
		s.setProperty(k + "item", p.item);
		s.setProperty(k + "ribbon", "" + p.ribbon);
		s.setProperty(k + "active", "" + p.activeSeconds);
		for (int i = 0; i < 4; i++)
			s.setProperty(k + "move" + i, "" + p.moves[i]);
	}

	/**
	 * 保存された個体を復元し、技枠と各項目を既存の制約に合わせる。
	 */
	private Pokemon loadP(Properties s, String k) {
		Pokemon p = new Pokemon(s.getProperty(k + "id", UUID.randomUUID().toString()),
				number(s, k + "species", 0, 0, 2), bool(s, k + "shiny", false), false,
				s.getProperty(k + "owner", trainer), random);
		p.bond = number(s, k + "bond", 0, 0, 255);
		p.x = coordinate(s, k + "x", .5);
		p.y = coordinate(s, k + "y", .5);
		p.unlockedMask = number(s, k + "unlockedMask", 1, 1, (1 << MOVES.length) - 1);
		p.out = bool(s, k + "out", false);
		p.favorite = bool(s, k + "favorite", false);
		p.ball = number(s, k + "ball", 0, 0, 7);
		p.name = InputRules.name(s.getProperty(k + "name", p.name));
		p.owner = InputRules.name(p.owner);
		p.sex = s.getProperty(k + "sex", p.sex);
		p.nature = s.getProperty(k + "nature", p.nature);
		p.ability = s.getProperty(k + "ability", p.ability);
		p.date = s.getProperty(k + "date", p.date);
		p.place = s.getProperty(k + "place", p.place);
		p.item = s.getProperty(k + "item", "なし");
		p.ribbon = bool(s, k + "ribbon", false);
		p.activeSeconds = lng(s, k + "active");
		Arrays.fill(p.moves, -1);
		for (int i = 0; i < 4; i++) {
			int m = number(s, k + "move" + i, -1, -1, MOVES.length - 1);
			p.assign(i, m);
		}
		return p;
	}

	/**
	 * 設定・個体・図鑑を一時ファイルへ保存し、直前バックアップを残して本体へ置き換える。
	 */
	void save(Path file) throws IOException {
		Properties s = new Properties();
		s.setProperty("format", "mascot-android-2");
		s.setProperty("autonomous", "" + autonomous);
		s.setProperty("powerSaving", "" + powerSaving);
		s.setProperty("vibration", "" + vibration);
		s.setProperty("speed", "" + speed);
		s.setProperty("volume", "" + volume);
		s.setProperty("eventInterval", "" + eventInterval);
		s.setProperty("trainer", trainer);
		s.setProperty("weather", weather);
		s.setProperty("size", "" + size);
		s.setProperty("clickFollow", "" + clickFollow);
		s.setProperty("events", "" + events);
		s.setProperty("debug", "" + debug);
		s.setProperty("focus", "" + focus);
		s.setProperty("sound", "" + sound);
		s.setProperty("autoStart", "" + autoStart);
		s.setProperty("idleMode", "" + idleMode);
		s.setProperty("berries", "" + berries);
		s.setProperty("seconds", "" + seconds);
		s.setProperty("repelUntil", "" + repelUntil);
		s.setProperty("berryReady", "" + berryReady);
		s.setProperty("flockPercent", "" + flockPercent);
		s.setProperty("wildPercent", "" + wildPercent);
		s.setProperty("hiddenPercent", "" + hiddenPercent);
		s.setProperty("shinyPercent", "" + shinyPercent);
		for (int i = 0; i < 8; i++)
			s.setProperty("stock" + i, "" + stock[i]);
		for (int i = 0; i < 3; i++) {
			s.setProperty("enabled" + i, "" + enabled[i]);
			for (int j = 0; j < 2; j++) {
				s.setProperty("seen" + i + j, "" + seen[i][j]);
				s.setProperty("caught" + i + j, "" + caught[i][j]);
			}
		}
		int n = 0;
		for (Pokemon p : party)
			if (!p.test)
				saveP(s, "party." + (n++) + ".", p);
		s.setProperty("party.count", "" + n);
		n = 0;
		for (Pokemon p : box)
			if (!p.test)
				saveP(s, "box." + (n++) + ".", p);
		s.setProperty("box.count", "" + n);
		s.setProperty("log.count", "" + log.size());
		for (int i = 0; i < log.size(); i++)
			s.setProperty("log." + i, log.get(i));
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		try (Writer w = Files.newBufferedWriter(tmp)) {
			s.store(w, "Mascot Agent v1");
		}
		if (Files.exists(file))
			Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
		try {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/**
	 * ファイル全体を検証してからモデルへ反映し、不正な入力で現在の手持ちを消さない。
	 */
	void load(Path file) throws IOException {
		if (!Files.exists(file)) {
			starter();
			return;
		}
		Properties s = new Properties();
		try (Reader r = Files.newBufferedReader(file)) {
			if (Files.size(file) > BackupArchive.MAX_ENTRY)
				throw new IOException("セーブデータの容量上限を超えています");
			s.load(r);
		}
		// 検証を完了してから現在の手持ちを変更する。空ファイルでの上書きを防ぐ。
		validate(s);
		party.clear();
		box.clear();
		log.clear();
		trainer = InputRules.name(s.getProperty("trainer", "TRAINER"));
		autonomous = bool(s, "autonomous", true);
		powerSaving = bool(s, "powerSaving", false);
		vibration = bool(s, "vibration", true);
		speed = number(s, "speed", 100, 25, 200);
		volume = number(s, "volume", 50, 0, 100);
		eventInterval = number(s, "eventInterval", 60, 10, 3600);
		weather = s.getProperty("weather", "自動");
		size = number(s, "size", 100, 50, 200);
		clickFollow = bool(s, "clickFollow", true);
		events = bool(s, "events", true);
		debug = bool(s, "debug", false);
		focus = bool(s, "focus", false);
		sound = bool(s, "sound", true);
		autoStart = bool(s, "autoStart", false);
		idleMode = bool(s, "idleMode", false);
		berries = number(s, "berries", 10, 0, 9999);
		seconds = lng(s, "seconds");
		repelUntil = lng(s, "repelUntil");
		berryReady = lng(s, "berryReady");
		flockPercent = number(s, "flockPercent", 3, 0, 100);
		wildPercent = number(s, "wildPercent", 15, 0, 100);
		hiddenPercent = number(s, "hiddenPercent", 12, 0, 100);
		shinyPercent = number(s, "shinyPercent", 2, 0, 100);
		for (int i = 0; i < 8; i++)
			stock[i] = number(s, "stock" + i, stock[i], 0, 9999);
		for (int i = 0; i < 3; i++) {
			enabled[i] = bool(s, "enabled" + i, false);
			for (int j = 0; j < 2; j++) {
				seen[i][j] = number(s, "seen" + i + j, 0, 0, Integer.MAX_VALUE);
				caught[i][j] = number(s, "caught" + i + j, 0, 0, Integer.MAX_VALUE);
			}
		}
		for (int i = 0; i < number(s, "party.count", 0, 0, 6); i++)
			party.add(loadP(s, "party." + i + "."));
		for (int i = 0; i < number(s, "box.count", 0, 0, 2000); i++) {
			Pokemon p = loadP(s, "box." + i + ".");
			p.out = false;
			box.add(p);
		}
		for (int i = 0; i < number(s, "log.count", 0, 0, 300); i++)
			log.add(s.getProperty("log." + i, ""));
	}

	/**
	 * 旧版の形式も受け付け、欠落・重複ID・上限超過は復元前に拒否する。
	 */
	private static void validate(Properties s) throws IOException {
		try {
			int partyCount = Integer.parseInt(s.getProperty("party.count", "-1"));
			int boxCount = Integer.parseInt(s.getProperty("box.count", "-1"));
			if (partyCount < 0 || partyCount > MAX_PARTY || boxCount < 0 || boxCount > 2000)
				throw new IllegalArgumentException("手持ち・ボックス件数が不正です");
			InputRules.name(s.getProperty("trainer", "TRAINER"));
			Set<String> ids = new HashSet<>();
			for (String group : new String[]{"party.", "box."}) {
				int count = group.equals("party.") ? partyCount : boxCount;
				for (int i = 0; i < count; i++) {
					String k = group + i + ".";
					String id = s.getProperty(k + "id", "");
					if (id.isEmpty() || !ids.add(id))
						throw new IllegalArgumentException("個体IDが欠落・重複しています");
					int species = Integer.parseInt(s.getProperty(k + "species", "-1"));
					if (species < 0 || species >= NAMES.length)
						throw new IllegalArgumentException("種類が不正です");
					InputRules.name(s.getProperty(k + "name", NAMES[species]));
					InputRules.name(s.getProperty(k + "owner", "TRAINER"));
				}
			}
		} catch (IllegalArgumentException e) {
			throw new IOException("セーブデータ検証失敗: " + e.getMessage(), e);
		}
	}

	/**
	 * 保存座標を有限の画面内座標へ補正し、不正値は既定位置へ戻す。
	 */
	private static double coordinate(Properties s, String key, double fallback) {
		try {
			double value = Double.parseDouble(s.getProperty(key));
			return Double.isFinite(value) ? Math.max(.05, Math.min(.86, value)) : fallback;
		} catch (Exception e) {
			return fallback;
		}
	}

	/**
	 * 技の名称・タイプ・解禁条件と採用世代をまとめる。
	 */
	static final class Move {

		private final String name, type;

		private final int bond;

		/**
		 * 画面に表示する名称・タイプと、解禁に必要ななつき度を受け取る。
		 */
		Move(String name, String type, int bond) {
			this.name = name;
			this.type = type;
			this.bond = bond;
		}

		/**
		 * 画面表示に使用する技名を返す。
		 */
		String name() {
			return name;
		}

		/**
		 * 技のタイプ表示を返す。
		 */
		String type() {
			return type;
		}

		/**
		 * 技を解禁するために必要ななつき度を返す。
		 */
		int bond() {
			return bond;
		}

		// おんがえし・あまいかおりは旧世代の技として採用し、SV習得技と区別する。
		String source() {
			return name.equals("おんがえし") ? "第7世代 / TM27" : name.equals("あまいかおり") ? "第2世代 / TM12" : "第9世代 / SV";
		}

		/**
		 * 本アプリでの技の遊び方を説明する文を返す。
		 */
		String description() {
			return name.equals("あまいかおり") ? "香りで野生の仲間を誘います（上限3匹）。" : "周囲に" + type + "タイプの光を広げて遊びます。対戦・端末への攻撃は行いません。";
		}
	}

	/**
	 * 識別IDを持つ個体の状態を管理し、進化や保存後も同じ個体として引き継ぐ。
	 */
	static class Pokemon {

		/**
		 * 保存・復元・画面遷移後も個体を特定する識別ID。
		 */
		final String id;

		int species, bond, ball;

		// 過去の解禁状態を保持し、技の入替えやなつき度調整で失わない。
		int unlockedMask = 1;

		double x = .5, y = .5;

		boolean shiny, out, favorite, test;

		String name, sex, nature, ability, owner, date, place, item = "なし";

		/**
		 * 装備中の技番号4枠。未選択の枠は-1として保存する。
		 */
		int[] moves = {0, -1, -1, -1};

		/**
		 * 連続操作による過剰ななつき度加算を防ぐための最終加算時刻。
		 */
		long lastBond;

		/**
		 * 個体が呼び出されていた累計秒数。収納中は加算しない。
		 */
		long activeSeconds;

		int captures;

		boolean ribbon;

		/**
		 * 新規または保存済みの識別IDを設定し、個体の種別・色違い・親情報を初期化する。
		 */
		Pokemon(int species, boolean shiny, boolean test, String owner, Random r) {
			this(UUID.randomUUID().toString(), species, shiny, test, owner, r);
		}

		/**
		 * 新規または保存済みの識別IDを設定し、個体の種別・色違い・親情報を初期化する。
		 */
		Pokemon(String id, int species, boolean shiny, boolean test, String owner, Random r) {
			this.id = id;
			this.species = species;
			this.shiny = shiny;
			this.test = test;
			this.owner = owner;
			name = NAMES[species];
			sex = r.nextBoolean() ? "♂" : "♀";
			nature = NATURES[r.nextInt(NATURES.length)];
			ability = ABILITIES[r.nextInt(ABILITIES.length)];
			date = LocalDate.now().toString();
			place = "はじまりの広場";
		}

		/**
		 * 最終加算からの間隔を確認し、ボール・持ち物の補正を含めてなつき度を更新する。
		 */
		void bond(int delta, long now) {
			if (now - lastBond >= 5000) {
				bond = Math.min(MAX_BOND,
						Math.max(0, bond + delta + (ball == 5 ? 1 : 0) + (item.equals("リボン") ? 1 : 0)));
				lastBond = now;
				if (bond >= 200)
					ribbon = true;
				unlock();
			}
		}

		/**
		 * 装備する技を検証する。同じ技が別枠にある場合は交換し、重複装備を防ぐ。
		 */
		boolean assign(int slot, int move) {
			if (slot < 0 || slot >= 4 || move < -1 || move >= MOVES.length || move >= 0 && !isUnlocked(move))
				return false;
			int old = moves[slot];
			for (int i = 0; i < 4; i++)
				if (i != slot && moves[i] == move && move >= 0)
					moves[i] = old;
			moves[slot] = move;
			return true;
		}

		/**
		 * 現在のなつき度で使える技を、失われない解禁記録へ追加する。
		 */
		void unlock() {
			for (int i = 0; i < MOVES.length; i++)
				if (bond >= MOVES[i].bond())
					unlockedMask |= 1 << i;
		}

		/**
		 * 最新の解禁状態を反映し、指定した技を使用できるか返す。
		 */
		boolean isUnlocked(int move) {
			unlock();
			return move >= 0 && move < MOVES.length && (unlockedMask & (1 << move)) != 0;
		}

		/**
		 * 一覧に表示する個体名・性別・色違い・試験用の区別を返す。
		 */
		@Override
		public String toString() {
			return (shiny ? "★ " : "") + name + " " + sex + (test ? " [TEST]" : "");
		}
	}
}

