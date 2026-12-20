package mascotagent;

import java.util.*;

/**
 * 呼び出し・移動・群れ・捕獲・収納の行動仕様を回帰検証する。
 */
public final class WorldTest {

	static int n;

	/**
	 * 条件を検証し、失敗時は項目名を付けて試験を中止する。
	 */
	static void check(boolean ok, String name) {
		if (!ok)
			throw new AssertionError(name);
		System.out.println("PASS " + name);
		n++;
	}

	/**
	 * 専用の一時データを使って回帰試験を順に実行し、成功件数を出力する。
	 */
	public static void main(String[] args) {
		Model m = new Model(new Random(5));
		m.starter();
		World w = new World(m);
		Model.Pokemon p = m.party.get(0);
		w.summon(p);
		check(w.actors.size() == 1 && p.out, "summon");
		for (int i = 0; i < 30; i++)
			w.tick(.05);
		World.Actor a = w.actor(p);
		check(a.state != World.State.BALL_OUT, "summon completes");
		World.State beforePet = a.state;
		w.pet(a);
		check(a.happy > 0 && a.state == beforePet, "pet reaction preserves action");
		for (int i = 0; i < 40; i++)
			w.tick(.05);
		check(a.happy == 0, "pet reaction expires");
		w.action(a, World.State.PLANTED);
		check(a.y == World.GROUND, "plant");
		w.hold(a, a.x, a.y - .12);
		check(a.state == World.State.HELD, "pull leaves");
		w.drop(a);
		check(a.state == World.State.FLY, "release flies");
		w.target(.3, .4);
		check(a.state == World.State.FOLLOW, "tap follow");
		check(w.flock(true) && w.flockCount() >= 15 && w.flockCount() <= 20, "15 to 20 flock");
		check(!w.flock(true), "no overlapping flock");
		for (int i = 0; i < 300; i++)
			w.tick(.05);
		check(w.flockCount() == 0, "flock exits screen");
		check(w.spawn(true, false, true), "test shiny spawn");
		World.Actor wild = w.actors.stream().filter(x -> x.wild).findFirst().orElseThrow();
		int count = m.party.size(), stock = m.stock[3];
		check(w.capture(wild, 3) && m.party.size() == count && m.stock[3] == stock, "test capture isolated");
		check(w.spawn(false, true, false), "hidden encounter");
		check(w.spawn(false, false, false) && w.spawn(false, false, false) && !w.spawn(false, false, false),
				"wild cap 3");
		w.stopEvents();
		check(w.wildCount() == 0, "stop event");
		w.recall(p);
		for (int i = 0; i < 20; i++)
			w.tick(.05);
		check(!p.out && w.actor(p) == null, "recall completes");
		w.summon(p);
		w.runAll();
		for (int i = 0; i < 500; i++)
			w.tick(.05);
		check(w.sequence == -1 && w.wildCount() == 3, "all event sequence");
		w.disable(0);
		check(w.actors.isEmpty() && !p.out, "category off clears actors");
		System.out.println("ALL PASS: " + n);
	}
}

