package mascotagent;

import java.util.*;

/**
 * Android に依存しない行動エンジン。座標は 0～1 の正規化座標。
 */
final class World {

	final Model m;

	final Random r;

	/**
	 * 現在表示する手持ち、野生、群れの個体。終了した一時個体はここから削除する。
	 */
	final ArrayList<Actor> actors = new ArrayList<>();

	double eventClock, activityClock, flockDelay;

	int sequence = -1;

	double sequenceClock;

	/**
	 * 画面高さに対する地面位置。画面サイズが変わっても比率を維持する。
	 */
	static final double GROUND = .86;

	/**
	 * 捕獲演出の進行と結果をプレイ画面へ伝える表示文。
	 */
	String captureMessage = "";

	/**
	 * 操作対象のモデルと乱数生成器を共有し、画面に依存しない行動状態を作る。
	 */
	World(Model m) {
		this.m = m;
		this.r = m.random;
	}

	/**
	 * 呼び出し状態と表示対象を同期し、収納済み・無効化された個体の表示を除去する。
	 */
	void sync() {
		actors.removeIf(a -> !a.wild && a.state != State.BALL_IN
				&& (!m.party.contains(a.p) || !a.p.out || !m.enabled[a.p.species]));
		for (Model.Pokemon p : m.party)
			if (p.out && m.enabled[p.species] && actor(p) == null) {
				Actor a = new Actor(p, false, false, p.x, p.y, State.BALL_OUT);
				a.wait = .65;
				actors.add(a);
			}
		if (!m.enabled[0])
			actors.removeIf(a -> a.wild && a.p.species == 0);
	}

	/**
	 * モデルの個体に対応する表示状態を探す。表示されていない場合はnullを返す。
	 */
	Actor actor(Model.Pokemon p) {
		for (Actor a : actors)
			if (a.p == p)
				return a;
		return null;
	}

	/**
	 * 手持ちの個体を呼び出し、収納演出中なら呼び出し演出へ切り替える。
	 */
	void summon(Model.Pokemon p) {
		if (!m.party.contains(p))
			return;
		m.enabled[p.species] = true;
		p.out = true;
		Actor a = actor(p);
		if (a != null && a.state == State.BALL_IN) {
			a.state = State.BALL_OUT;
			a.wait = .65;
		}
		sync();
	}

	/**
	 * 個体を収納状態にし、表示中なら収納演出を開始する。
	 */
	void recall(Model.Pokemon p) {
		p.out = false;
		Actor a = actor(p);
		if (a != null) {
			a.state = State.BALL_IN;
			a.wait = .65;
		}
	}

	/**
	 * 種別の表示を無効化し、関連する個体と連続イベントを停止する。
	 */
	void disable(int species) {
		m.enabled[species] = false;
		for (Model.Pokemon p : m.party)
			if (p.species == species)
				p.out = false;
		actors.removeIf(a -> a.p.species == species);
		if (species == 0)
			sequence = -1;
	}

	/**
	 * タップ追跡が有効な個体へ、画面範囲に補正した追跡目標を設定する。
	 */
	void target(double x, double y) {
		if (!m.clickFollow)
			return;
		for (Actor a : actors)
			if (!a.wild && a.state != State.HELD && a.state != State.BALL_IN && a.state != State.BALL_OUT
					&& a.state != State.PLANTED) {
				a.tx = clamp(x, .04, .96);
				a.ty = clamp(y, .07, GROUND);
				a.state = State.FOLLOW;
				a.wait = 4;
			}
	}

	/**
	 * 手持ち個体に触れた際のなつき度加算を依頼する。連続加算は個体側で制限する。
	 */
	void pet(Actor a) {
		// 表示だけの喜び時間。行動や保存データを上書きせず、連続タップで延長する。
		a.happy = 1.8;
		if (!a.wild)
			a.p.bond(1, System.currentTimeMillis());
	}

	/**
	 * 引抜きに必要な距離を確認し、保持位置を画面範囲内へ補正する。
	 */
	void hold(Actor a, double x, double y) {
		if ((a.state == State.PLANTED || a.state == State.HIDDEN) && y > a.y - .055)
			return;
		a.state = State.HELD;
		a.x = clamp(x, .04, .96);
		a.y = clamp(y, .04, GROUND);
		if (!a.wild) {
			a.p.x = a.x;
			a.p.y = a.y;
		}
	}

	/**
	 * ドラッグを終えた個体を飛行状態へ戻し、遊んだことをなつき度へ反映する。
	 */
	void drop(Actor a) {
		if (a.state == State.HELD) {
			a.state = State.FLY;
			a.wait = 4;
			pet(a);
		}
	}

	/**
	 * 指定された行動の継続時間と開始位置を設定する。群れ個体の個別操作は行わない。
	 */
	void action(Actor a, State state) {
		if (a == null || a.flock)
			return;
		a.state = state;
		a.wait = state == State.PLANTED ? 20 : state == State.SLEEP ? 12 : 4;
		if (state == State.PLANTED || state == State.WALK)
			a.y = GROUND;
		if (state == State.HIDDEN) {
			a.x = .12 + .18 * r.nextInt(5);
			a.y = .78;
		}
	}

	/**
	 * 装備・解禁済みの技を遊びの演出として実行する。香りの技は野生出現も試みる。
	 */
	void move(Actor a, int slot) {
		if (a == null || a.wild || slot < 0 || slot > 3)
			return;
		int i = a.p.moves[slot];
		if (i < 0 || !a.p.isUnlocked(i))
			return;
		a.effect = Model.MOVES[i].name();
		a.state = State.MOVE;
		a.wait = 2.8;
		a.p.bond(2, System.currentTimeMillis());
		if (i == 11)
			spawn(false, false, false);
	}

	/**
	 * 群れを除いた野生個体数を数え、同時出現上限の判定に使う。
	 */
	int wildCount() {
		int n = 0;
		for (Actor a : actors)
			if (a.wild && !a.flock)
				n++;
		return n;
	}

	/**
	 * 画面に残っている群れ個体を数え、重複イベントを防ぐ。
	 */
	int flockCount() {
		int n = 0;
		for (Actor a : actors)
			if (a.flock)
				n++;
		return n;
	}

	/**
	 * 出現上限を確認して野生個体を作り、通常イベントだけ図鑑へ記録する。
	 */
	boolean spawn(boolean shiny, boolean hidden, boolean test) {
		if (!m.enabled[0] || wildCount() >= 3)
			return false;
		Model.Pokemon p = m.newPokemon(0, shiny, test);
		p.place = hidden ? "アイコン付近" : "地面";
		Actor a = new Actor(p, true, false, .10 + r.nextDouble() * .8, GROUND, hidden ? State.HIDDEN : State.PLANTED);
		if (hidden) {
			a.x = .12 + .18 * r.nextInt(5);
			a.y = .78;
		}
		a.wait = 60;
		actors.add(a);
		m.discover(0, shiny, test);
		return true;
	}

	/**
	 * 重複する群れがない場合に15～20匹を作り、画面を横切る速度を設定する。
	 */
	boolean flock(boolean test) {
		if (!m.enabled[0] || flockCount() > 0)
			return false;
		int n = 15 + r.nextInt(6);
		for (int i = 0; i < n; i++) {
			Actor a = new Actor(m.newPokemon(0, false, test), true, true, 1.08 + r.nextDouble() * .65,
					.12 + r.nextDouble() * .65, State.FLOCK);
			a.vx = -.15 - r.nextDouble() * .12;
			a.vy = r.nextDouble() * .07;
			actors.add(a);
		}
		return true;
	}

	/**
	 * 野生個体の捕獲結果を反映し、成功時は表示から外す。ロジック試験でも使用する。
	 */
	boolean capture(Actor a, int ball) {
		if (!actors.contains(a) || !a.wild || a.flock || a.state == State.HELD)
			return false;
		boolean ok = m.capture(a.p, ball);
		if (ok)
			actors.remove(a);
		else {
			a.state = State.FLY;
			a.wait = 4;
		}
		return ok;
	}

	/**
	 * 投球後の揺れ演出中は再度投げられない。在庫は判定時に一度だけ消費する。
	 */
	boolean beginCapture(Actor a, int ball) {
		if (a == null || !actors.contains(a) || !a.wild || a.flock || a.state == State.HELD || a.state == State.CAPTURE
				|| ball < 0 || ball >= Model.BALLS.length || (!a.p.test && m.stock[ball] <= 0))
			return false;
		a.captureBall = ball;
		a.state = State.CAPTURE;
		a.wait = 2.8;
		captureMessage = "ボールがゆれている…";
		return true;
	}

	/**
	 * 一時的な野生個体と連続イベントを停止し、手持ちは維持する。
	 */
	void stopEvents() {
		actors.removeIf(a -> a.wild);
		sequence = -1;
	}

	/**
	 * 試験用イベントの連続実行を初期化する。既存の一時イベントは先に終了する。
	 */
	void runAll() {
		if (!m.enabled[0])
			return;
		stopEvents();
		sequence = 0;
		sequenceClock = 0;
	}

	/**
	 * 経過秒数に応じて活動・イベント・演出を更新し、終了した一時個体を削除する。
	 */
	void tick(double dt) {
		// 復帰直後などの大きな時間差を制限し、表示対象を最新の呼び出し状態へそろえる。
		dt = clamp(dt, 0, .1);
		sync();
		if (m.focus)
			return;
		eventClock += dt;
		activityClock += dt;
		// 通常の呼び出し個体だけ活動時間を加算し、試験個体・収納個体を実績に含めない。
		if (activityClock >= 1) {
			activityClock -= 1;
			if (actors.stream().anyMatch(a -> !a.wild && !a.p.test && a.p.out))
				m.seconds++;
			for (Actor a : actors)
				if (!a.wild && !a.p.test && a.p.out && a.state != State.BALL_IN) {
					a.p.activeSeconds++;
					if (a.p.activeSeconds % 1800 == 0)
						a.p.bond(2, System.currentTimeMillis());
				}
		}
		// 試験イベントは順番に発生させ、通常の抽選と重なることを抑える。
		if (sequence >= 0) {
			sequenceClock -= dt;
			if (sequenceClock <= 0) {
				switch (sequence++) {
					case 0 :
						flock(true);
						sequenceClock = 12;
						break;
					case 1 :
						spawn(false, false, true);
						sequenceClock = 4;
						break;
					case 2 :
						spawn(true, false, true);
						sequenceClock = 4;
						break;
					case 3 :
						spawn(false, true, true);
						sequence = -1;
						break;
					default :
						sequence = -1;
				}
			}
		}
		// 設定した周期で自然イベントを抽選する。虫よけの有効期間中は抽選しない。
		if (eventClock >= m.eventInterval) {
			eventClock = 0;
			if (sequence < 0 && m.events && System.currentTimeMillis() >= m.repelUntil) {
				if (r.nextInt(100) < m.flockPercent)
					flock(false);
				if (r.nextInt(100) < m.wildPercent)
					spawn(r.nextInt(100) < m.shinyPercent, false, false);
				if (r.nextInt(100) < m.hiddenPercent)
					spawn(r.nextInt(100) < m.shinyPercent, true, false);
			}
		}
		// 演出終了や画面外へ出た一時個体を、イテレーター経由で安全に削除する。
		for (Iterator<Actor> it = actors.iterator(); it.hasNext();) {
			Actor a = it.next();
			a.age += dt;
			a.happy = Math.max(0, a.happy - dt);
			a.wait -= dt;
			a.angle += dt * 13;
			if (a.state == State.CAPTURE) {
				if (a.wait <= 0) {
					boolean success = m.capture(a.p, a.captureBall);
					captureMessage = success ? (a.p.test ? "TEST捕獲成功（記録なし）" : "つかまえた！") : "ボールから飛び出した！";
					if (success)
						it.remove();
					else {
						a.state = State.FLY;
						a.wait = 5;
					}
				}
				continue;
			}
			if (a.flock) {
				a.x += a.vx * dt;
				a.y = clamp(a.y + Math.sin(a.age * 3) * a.vy * dt, .07, GROUND);
				if (a.x < -.12)
					it.remove();
				continue;
			}
			if (a.wild && a.age > 90 && a.state != State.HELD) {
				it.remove();
				continue;
			}
			if (a.state == State.BALL_IN) {
				if (a.wait <= 0)
					it.remove();
				continue;
			}
			if (a.state == State.BALL_OUT) {
				if (a.wait <= 0) {
					a.state = State.FLY;
					a.wait = 5;
				}
				continue;
			}
			if (a.state == State.HELD)
				continue;
			// 手動操作・ボール演出は許可し、自律移動だけを停止する。
			if (!m.autonomous && a.state != State.FOLLOW && a.state != State.MOVE)
				continue;
			if (a.state == State.FOLLOW) {
				double dx = a.tx - a.x, dy = a.ty - a.y, d = Math.hypot(dx, dy);
				if (d < .015 || a.wait <= 0) {
					a.state = State.IDLE;
					a.wait = 2;
					pet(a);
				} else {
					double step = Math.min(d, .38 * dt);
					a.x += dx / d * step;
					a.y += dy / d * step;
				}
				continue;
			}
			if (a.state == State.PLANTED || a.state == State.HIDDEN || a.state == State.SLEEP || a.state == State.IDLE
					|| a.state == State.MOVE) {
				if (a.wait <= 0 && !a.wild) {
					if (a.state == State.IDLE && r.nextInt(3) == 0) {
						a.state = State.PLANTED;
						a.y = GROUND;
						a.wait = 20 + r.nextInt(30);
					} else {
						a.state = State.FLY;
						a.vx = (r.nextBoolean() ? 1 : -1) * (.06 + r.nextDouble() * .12);
						a.vy = (r.nextDouble() - .5) * .12;
						a.wait = 3 + r.nextInt(8);
					}
				} else if (a.wait <= 0 && a.wild && a.state == State.IDLE) {
					a.state = State.FLY;
					a.wait = 6;
				}
				continue;
			}
			if (a.state == State.FLY || a.state == State.WALK) {
				double step = dt * m.speed / 100.;
				if (a.vx == 0)
					a.vx = .13;
				a.x += a.vx * step;
				a.y += a.state == State.WALK ? 0 : (a.vy + Math.sin(a.age * 3) * .02) * step;
				if (a.x < .05 || a.x > .95) {
					a.vx = -a.vx;
					a.x = clamp(a.x, .05, .95);
				}
				if (a.y < .1 || a.y > GROUND) {
					a.vy = -a.vy;
					a.y = clamp(a.y, .1, GROUND);
				}
				if (a.wait <= 0) {
					a.state = State.IDLE;
					a.wait = 15 + r.nextInt(25);
				}
			}
		}
	}

	/**
	 * 値を指定範囲へ収め、座標や経過時間が許容範囲を外れることを防ぐ。
	 */
	static double clamp(double x, double min, double max) {
		return Math.max(min, Math.min(max, x));
	}

	enum State {

		IDLE, FLY, WALK, SLEEP, PLANTED, HELD, FOLLOW, HIDDEN, FLOCK, MOVE, BALL_IN, BALL_OUT, CAPTURE
	}

	/**
	 * 画面に出ている個体の移動座標・行動状態・演出時間を保持する。
	 */
	static final class Actor {

		final Model.Pokemon p;

		final boolean wild, flock;

		State state;

		double x, y, vx, vy, tx, ty, age, wait, angle;

		// なでられた反応の残り秒数。セーブには含めない一時的な表示状態。
		double happy;

		String effect = "";

		int captureBall;

		/**
		 * 表示対象の個体と区分、初期位置・行動を受け取る。座標は画面比率で管理する。
		 */
		Actor(Model.Pokemon p, boolean wild, boolean flock, double x, double y, State state) {
			this.p = p;
			this.wild = wild;
			this.flock = flock;
			this.x = x;
			this.y = y;
			this.state = state;
		}
	}
}

