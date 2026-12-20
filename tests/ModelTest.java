package mascotagent;

import java.nio.file.*;
import java.util.*;

/**
 * Java標準の簡易回帰テスト。外部ライブラリ不要。
 */
public final class ModelTest {

	static int n;

	/**
	 * 条件を検証し、失敗時は項目名を付けて試験を中止する。
	 */
	static void check(boolean ok, String msg) {
		if (!ok)
			throw new AssertionError(msg);
		n++;
		System.out.println("PASS " + msg);
	}

	/**
	 * 専用の一時データを使って回帰試験を順に実行し、成功件数を出力する。
	 */
	public static void main(String[] args) throws Exception {
		Model m = new Model(new Random(8));
		m.starter();
		check(m.party.size() == 1, "starter");
		Model.Pokemon p = m.party.get(0);
		check(!p.assign(1, 5), "locked move rejected");
		p.bond = 150;
		check(p.assign(1, 5) && p.assign(2, 4), "unlocked moves");
		check(p.assign(2, 5) && p.moves[1] == 4 && p.moves[2] == 5, "move swap without duplicate");
		check(!p.assign(4, 1), "four slots only");
		p.bond = 254;
		p.bond(5, 10000);
		check(p.bond == 255, "bond capped");
		p.bond(-20, 11000);
		check(p.bond == 255, "bond cooldown");
		check(m.evolve(p) && p.species == 1, "friendship evolution");
		check(m.evolve(p) && p.species == 2, "second evolution");
		check(!m.evolve(p), "final form");
		m.stock[3] = 10;
		for (int i = 0; i < 7; i++) {
			Model.Pokemon wild = m.newPokemon(0, i % 2 == 0, false);
			m.discover(0, wild.shiny, false);
			check(m.capture(wild, 3), "master ball capture " + i);
		}
		check(m.party.size() == 6 && m.box.size() == 2, "party limit and box overflow");
		check(!m.withdraw(m.box.get(0)), "full party blocks withdraw");
		check(m.store(p) && m.withdraw(p) && m.party.size() == 6, "store and withdraw");
		int count = m.party.size() + m.box.size(), stock = m.stock[3], seen = m.seen[0][1];
		Model.Pokemon test = m.newPokemon(0, true, true);
		m.discover(0, true, true);
		check(m.capture(test, 3) && count == m.party.size() + m.box.size() && stock == m.stock[3]
				&& seen == m.seen[0][1], "TEST does not change roster, stock or dex");
		p.favorite = true;
		p.name = "テスト名";
		p.out = true;
		m.enabled[2] = true;
		m.berryReady = 123456;
		m.shinyPercent = 4;
		Path file = Files.createTempDirectory("mascot-save").resolve("save.properties");
		m.save(file);
		Model copy = new Model(new Random(2));
		copy.load(file);
		Model.Pokemon q = copy.party.stream().filter(x -> x.id.equals(p.id)).findFirst().orElseThrow();
		check(q.name.equals(p.name) && q.favorite && q.out && q.bond == 255 && q.species == 2
				&& Arrays.equals(q.moves, p.moves), "individual round trip");
		check(copy.party.size() == 6 && copy.box.size() == 2 && copy.enabled[2] && copy.shinyPercent == 4
				&& copy.berryReady == 123456, "settings/roster round trip");
		m.save(file);
		check(Files.exists(file.resolveSibling("save.properties.bak")), "backup created");
		System.out.println("ALL PASS: " + n);
	}
}

