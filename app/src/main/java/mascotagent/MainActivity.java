package mascotagent;

import java.io.*;
import java.nio.file.*;
import java.nio.file.Path;
import java.util.*;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/**
 * 設定・手持ち・図鑑・技・イベントの操作画面。
 */
public final class MainActivity extends Activity {

	/**
	 * 画面と常駐サービスで共有するセッション。
	 */
	Session s;

	/**
	 * 設定・手持ち・図鑑・保存データの操作対象。
	 */
	Model m;

	/**
	 * 呼び出し・収納・自律行動を担当する共通エンジン。
	 */
	World w;

	/**
	 * 画面全体と、ページごとに差し替える本文の表示領域。
	 */
	LinearLayout root, body;

	/**
	 * 現在の専用プレイ画面。再表示時に描画を再開するため保持する。
	 */
	PlayView play;

	/**
	 * 戻る操作と画面回転後の復元に使うページ識別子。
	 */
	String page = "settings";

	/**
	 * 初期状態と画面要素を準備し、起動時の表示を構築する。
	 */
	@Override
	public void onCreate(Bundle b) {
		super.onCreate(b);
		s = Session.get(this);
		m = s.model;
		w = s.world;
		showSettings();
		String id = getIntent().getStringExtra("actor");
		if (id != null) {
			showPlay();
			for (World.Actor a : new ArrayList<>(w.actors))
				if (a.p.id.equals(id)) {
					actorMenu(a);
					break;
				}
		}
	}

	/**
	 * 画面が操作可能になったため、停止していた更新・描画を再開する。
	 */
	@Override
	protected void onResume() {
		super.onResume();
		s.playing = true;
		s.refresh();
		if (play != null)
			play.invalidate();
	}

	/**
	 * 画面離脱に合わせて更新を止め、必要な状態を保存する。
	 */
	@Override
	protected void onPause() {
		s.playing = false;
		s.refresh();
		s.save();
		super.onPause();
	}

	/**
	 * 回転後に閲覧ページを復元する。個体の位置はSessionの正規化座標を共有する。
	 */
	@Override
	protected void onSaveInstanceState(Bundle state) {
		state.putString("page", page);
		super.onSaveInstanceState(state);
	}

	/**
	 * 保存されたページ識別子から、回転前の主要画面を再構築する。
	 */
	@Override
	protected void onRestoreInstanceState(Bundle state) {
		super.onRestoreInstanceState(state);
		String saved = state.getString("page", "settings");
		switch (saved) {
			case "play" :
				showPlay();
				break;
			case "party" :
				roster(false);
				break;
			case "box" :
				roster(true);
				break;
			case "dex" :
				dex();
				break;
			case "bag" :
				bag();
				break;
			case "report" :
				report();
				break;
			case "icons" :
				iconSettings();
				break;
			case "eventSettings" :
				eventSettings();
				break;
			default :
				showSettings();
		}
	}

	/**
	 * 常駐メニューから既存画面を再利用し、Activityの重複を防止する。
	 */
	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		setIntent(intent);
		String id = intent.getStringExtra("actor");
		if (id != null) {
			showPlay();
			for (World.Actor actor : new ArrayList<>(w.actors))
				if (actor.p.id.equals(id)) {
					actorMenu(actor);
					break;
				}
		}
	}

	/**
	 * 現在のページに応じて設定画面へ戻るか、通常の戻る操作へ渡す。
	 */
	@Override
	public void onBackPressed() {
		if (!page.equals("settings"))
			showSettings();
		else
			super.onBackPressed();
	}

	/**
	 * 起動時の設定画面を表示し、種別・行動・電源・音・常駐機能の操作をまとめる。
	 */
	void showSettings() {
		base("Mascot Agent  /  せってい", "settings", true);
		line("Ver.1.2.0   OFFLINE / Android");
		Spinner cat = new Spinner(this);
		cat.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"ポケモン"}));
		body.addView(cat);
		for (int i = 0; i < 3; i++) {
			final int n = i;
			LinearLayout r = new LinearLayout(this);
			r.setGravity(Gravity.CENTER_VERTICAL);
			r.addView(iconView(i * 2), new LinearLayout.LayoutParams(dp(48), dp(48)));
			Switch sw = new Switch(this);
			sw.setText(Model.NAMES[i] + "  ON / OFF");
			sw.setChecked(m.enabled[i]);
			sw.setOnCheckedChangeListener((b, on) -> {
				if (on) {
					m.enabled[n] = true;
					for (Model.Pokemon p : m.party)
						if (p.species == n)
							w.summon(p);
				} else
					w.disable(n);
				s.save();
			});
			r.addView(sw, new LinearLayout.LayoutParams(0, -2, 1));
			body.addView(r);
		}
		add("アイコン設定", this::iconSettings);
		add("あそぶ / プレイ画面", this::showPlay);
		add("てもちポケモン  " + m.party.size() + " / 6", () -> roster(false));
		add("ボックス  " + m.box.size(), () -> roster(true));
		add("ずかん", this::dex);
		add("バッグ / きのみ・ボール", this::bag);
		add("トレーナー / レポート", this::report);
		add("イベント設定", this::eventSettings);
		add("擬似天候：" + m.weather, () -> choose("擬似天候", new String[]{"自動", "はれ", "くもり", "あめ", "ゆき"}, i -> {
			m.weather = new String[]{"自動", "はれ", "くもり", "あめ", "ゆき"}[i];
			s.save();
			showSettings();
		}));
		toggle("クリック・タップ追跡", m.clickFollow, v -> m.clickFollow = v);
		toggle("自然イベント", m.events, v -> m.events = v);
		toggle("自律行動", m.autonomous, v -> m.autonomous = v);
		toggle("省電力ﾓｰﾄﾞ", m.powerSaving, v -> m.powerSaving = v);
		toggle("待ち受けﾓｰﾄﾞ", m.idleMode, v -> m.idleMode = v);
		toggle("振動", m.vibration, v -> m.vibration = v);
		toggle("効果音", m.sound, v -> m.sound = v);
		add("音量：" + m.volume + "%", () -> choose("音量", new String[]{"0%", "25%", "50%", "75%", "100%"}, i -> {
			m.volume = i * 25;
			s.save();
			s.effects.feedback();
			showSettings();
		}));
		add("行動速度：" + m.speed + "%", () -> choose("行動速度", new String[]{"25%", "50%", "100%", "150%", "200%"}, i -> {
			m.speed = new int[]{25, 50, 100, 150, 200}[i];
			s.save();
			showSettings();
		}));
		toggle("集中モード", m.focus, v -> m.focus = v);
		toggle("行動状態表示", m.debug, v -> m.debug = v);
		add("表示サイズ：" + m.size + "%",
				() -> choose("表示サイズ", new String[]{"50%", "75%", "100%", "125%", "150%", "200%"}, i -> {
					m.size = new int[]{50, 75, 100, 125, 150, 200}[i];
					s.save();
					showSettings();
				}));
		add("常駐表示を開始", this::startOverlay);
		add("常駐表示を停止", () -> stopService(new Intent(this, OverlayService.class)));
		add("ライブ壁紙を設定", () -> {
			try {
				startActivity(new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
						WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
						new ComponentName(this, MascotWallpaper.class)));
			} catch (Exception e) {
				msg("端末の壁紙設定から選択してください");
			}
		});
		add("遊び方", () -> new AlertDialog.Builder(this).setTitle("あそびかた").setMessage(
				"ONで呼び出し。プレイ画面でタップ・ドラッグ・長押し。土に潜ったハネッコは草を上に引く。野生個体は長押しから捕獲。常駐は重ねて表示の許可が必要です。他アプリのタップやアイコンの監視は行いません。")
				.setPositiveButton("OK", null).show());
		if (!s.error.isEmpty())
			line(s.error);
	}

	/**
	 * 専用プレイ画面とイベント・ボール・一括収納の操作欄を表示する。
	 */
	void showPlay() {
		base("あそぶ", "play", false);
		LinearLayout row = new LinearLayout(this);
		row.addView(button("イベント", () -> events()), new LinearLayout.LayoutParams(0, -2, 1));
		row.addView(button("ボール", () -> choose("投げるボール", Model.BALLS, i -> {
			play.ball = i;
			msg("野生ポケモンに向けてフリック");
		})), new LinearLayout.LayoutParams(0, -2, 1));
		row.addView(button("全収納", () -> {
			for (Model.Pokemon p : m.party)
				w.recall(p);
			s.save();
		}), new LinearLayout.LayoutParams(0, -2, 1));
		body.addView(row);
		play = new PlayView(this);
		body.addView(play, new LinearLayout.LayoutParams(-1, 0, 1));
	}

	/**
	 * 手持ちまたはボックスの一覧を表示する。手持ちには一括呼び出し・収納を用意する。
	 */
	void roster(boolean box) {
		base(box ? "ボックス" : "てもちポケモン  " + m.party.size() + " / 6", box ? "box" : "party", true);
		ArrayList<Model.Pokemon> list = box ? m.box : m.party;
		if (!box) {
			add("ぜんいんだす", () -> {
				for (Model.Pokemon p : m.party)
					w.summon(p);
				s.save();
				roster(false);
			});
			add("ぜんいんもどす", () -> {
				for (Model.Pokemon p : m.party)
					w.recall(p);
				s.save();
				roster(false);
			});
		}
		for (Model.Pokemon p : new ArrayList<>(list)) {
			LinearLayout r = new LinearLayout(this);
			View icon = iconView(p.species * 2 + (p.shiny ? 1 : 0));
			r.addView(icon, new LinearLayout.LayoutParams(dp(50), dp(50)));
			r.addView(button(p + "  ♡" + p.bond + (box ? "" : p.out ? "  活動中" : "  収納中"), () -> pokemonMenu(p, box)),
					new LinearLayout.LayoutParams(0, -2, 1));
			body.addView(r);
		}
		if (!box)
			for (int i = list.size(); i < 6; i++)
				line("○ あきスロット");
	}

	/**
	 * 選択した個体の操作メニューを表示し、手持ちとボックスに応じて操作を切り替える。
	 */
	void pokemonMenu(Model.Pokemon p, boolean box) {
		String[] opts = {box ? "てもちにいれる" : p.out ? "ボールにもどす" : "ボールからだす", box ? "つよさをみる" : "ボックスにあずける", "つよさをみる",
				"わざのくみかえ", "ニックネーム", "お気に入り切替", "きのみをあげる", "もちもの", "しんか", "にがす"};
		choose(p.toString(), opts, i -> {
			switch (i) {
				case 0 :
					if (box) {
						if (!m.withdraw(p))
							msg("手持ちは6体まで");
					} else if (p.out)
						w.recall(p);
					else
						w.summon(p);
					break;
				case 1 :
					if (box) {
						detail(p);
						return;
					}
					w.recall(p);
					m.store(p);
					break;
				case 2 :
					detail(p);
					return;
				case 3 :
					moves(p);
					return;
				case 4 :
					input("ニックネーム", p.name, v -> {
						p.name = v;
						roster(box);
					});
					return;
				case 5 :
					p.favorite = !p.favorite;
					break;
				case 6 :
					berry(p);
					break;
				case 7 :
					choose("もちもの", Model.ITEMS, j -> {
						p.item = Model.ITEMS[j];
						s.save();
						roster(box);
					});
					return;
				case 8 :
					evolve(p);
					return;
				case 9 :
					confirm("野生に戻しますか？", () -> {
						w.recall(p);
						m.release(p);
						s.save();
						roster(box);
					});
					return;
			}
			s.save();
			roster(box);
		});
	}

	/**
	 * なつき度・性格・出会い情報など、選択した個体の詳細を表示する。
	 */
	void detail(Model.Pokemon p) {
		new AlertDialog.Builder(this).setTitle(p.toString())
				.setMessage("なつき度：" + p.bond + " / 255\n性格：" + p.nature + "\n特性：" + p.ability + "\n親：" + p.owner
						+ "\n出会った日：" + p.date + "\n場所：" + p.place + "\nボール：" + Model.BALLS[p.ball] + "\nもちもの：" + p.item
						+ "\nリボン：" + (p.ribbon ? "あり" : "なし") + "\nお気に入り：" + (p.favorite ? "★" : "－"))
				.setPositiveButton("OK", null).show();
	}

	/**
	 * 技4枠の組み換え画面を表示し、解禁状態・タイプ・採用世代を案内する。
	 */
	void moves(Model.Pokemon p) {
		base(p.name + " / わざ", "moves", true);
		line("なつき度 " + p.bond + " / 255");
		for (int i = 0; i < 4; i++) {
			final int slot = i;
			add((i + 1) + "  " + (p.moves[i] < 0 ? "――" : Model.MOVES[p.moves[i]].name()), () -> {
				String[] names = new String[Model.MOVES.length + 1];
				names[0] = "はずす";
				for (int j = 0; j < Model.MOVES.length; j++) {
					Model.Move mv = Model.MOVES[j];
					names[j + 1] = mv.name() + " / " + mv.type() + " / " + mv.source()
							+ (!p.isUnlocked(j) ? " 🔒 " + mv.bond() : "");
				}
				choose("わざ選択", names, j -> {
					if (!p.assign(slot, j - 1))
						msg("なつき度が不足しています");
					s.save();
					moves(p);
				});
			});
		}
	}

	/**
	 * なつき度が実際に増えた場合だけきのみを消費し、連続操作での無駄な消費を防ぐ。
	 */
	void berry(Model.Pokemon p) {
		if (m.berries <= 0) {
			msg("きのみがありません");
			return;
		}
		int before = p.bond;
		p.bond(3, System.currentTimeMillis());
		if (p.bond != before)
			m.berries--;
		s.save();
		msg("なつき度 " + p.bond);
	}

	/**
	 * 進化の意思を確認し、条件を満たした場合だけ姿と図鑑を更新する。
	 */
	void evolve(Model.Pokemon p) {
		confirm("しんかしますか？", () -> {
			if (!m.evolve(p))
				msg("なつき度が不足、または最終進化です");
			else {
				if (p.out)
					m.enabled[p.species] = true;
				msg(p.name + " に進化！");
			}
			s.save();
			showSettings();
		});
	}

	/**
	 * 表示中の個体を長押しした際のメニュー。野生個体には捕獲操作を用意する。
	 */
	void actorMenu(World.Actor a) {
		if (!w.actors.contains(a))
			return;
		if (a.wild) {
			choose(a.p.toString(), new String[]{"つかまえる", "とびだす", "とじる"}, i -> {
				if (i == 0)
					choose("ボール", Model.BALLS, j -> capture(a, j));
				if (i == 1)
					w.action(a, World.State.FLY);
			});
			return;
		}
		choose(a.p.name, new String[]{"あそぶ / なでる", "こうどう", "わざ", "イベント", "つよさをみる", "わざのくみかえ", "ボールにもどす", "とじる"}, i -> {
			switch (i) {
				case 0 :
					w.pet(a);
					break;
				case 1 :
					choose("こうどう", new String[]{"ふわふわ", "そらをとぶ", "あるく", "ねむる", "つちにもぐる", "とびだす", "かくれんぼ"},
							j -> w.action(a, new World.State[]{World.State.IDLE, World.State.FLY, World.State.WALK,
									World.State.SLEEP, World.State.PLANTED, World.State.FLY, World.State.HIDDEN}[j]));
					break;
				case 2 :
					String[] names = new String[4];
					for (int j = 0; j < 4; j++)
						names[j] = a.p.moves[j] < 0 ? "――" : Model.MOVES[a.p.moves[j]].name();
					choose("わざ", names, j -> {
						w.move(a, j);
						s.save();
					});
					break;
				case 3 :
					events();
					break;
				case 4 :
					detail(a.p);
					break;
				case 5 :
					moves(a.p);
					break;
				case 6 :
					w.recall(a.p);
					break;
			}
			s.save();
		});
	}

	/**
	 * 捕獲演出の開始可否を確認し、投球操作の結果を通知する。
	 */
	void capture(World.Actor a, int ball) {
		boolean ok = w.beginCapture(a, ball);
		if (ok)
			s.effects.feedback();
		msg(ok ? "ボールを投げました" : "投球できません / 在庫・状態を確認");
		s.save();
	}

	/**
	 * 試験用の野生・群れイベントを選択する。試験捕獲は通常の記録へ反映しない。
	 */
	void events() {
		choose("イベント / TEST", new String[]{"なかまをよぶ", "なかまをはっけん", "いろちがいをはっけん", "くさむらイベント", "すべてのイベント", "イベントをとめる"},
				i -> {
					boolean ok = true;
					switch (i) {
						case 0 :
							ok = w.flock(true);
							break;
						case 1 :
							ok = w.spawn(false, false, true);
							break;
						case 2 :
							ok = w.spawn(true, false, true);
							break;
						case 3 :
							ok = w.spawn(false, true, true);
							break;
						case 4 :
							w.runAll();
							break;
						case 5 :
							w.stopEvents();
							break;
					}
					if (!ok)
						msg("ハネッコをONにするか、イベント終了を待ってください");
				});
	}

	/**
	 * 抽選間隔と発生率を編集し、独立した試験画面への入口を用意する。
	 */
	void eventSettings() {
		base("イベント設定", "eventSettings", true);
		add("抽選間隔：" + m.eventInterval + "秒",
				() -> choose("抽選間隔", new String[]{"10秒", "30秒", "60秒", "120秒", "300秒"}, i -> {
					m.eventInterval = new int[]{10, 30, 60, 120, 300}[i];
					s.save();
					eventSettings();
				}));
		String[] names = {"群れ飛行", "土仲間", "草むら", "色違い（出現時）"};
		int[] vals = {m.flockPercent, m.wildPercent, m.hiddenPercent, m.shinyPercent};
		for (int i = 0; i < 4; i++) {
			final int n = i;
			TextView t = text(names[i] + "  " + vals[i] + "%", 15);
			body.addView(t);
			SeekBar bar = new SeekBar(this);
			bar.setMax(100);
			bar.setProgress(vals[i]);
			body.addView(bar);
			bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {

				/**
				 * スライダー操作開始時の通知を受け取る。開始時点では保存しない。
				 */
				public void onStartTrackingTouch(SeekBar b) {
				}

				/**
				 * スライダー操作が確定した時点で設定を保存する。
				 */
				public void onStopTrackingTouch(SeekBar b) {
					s.save();
				}

				/**
				 * スライダーの数値を表示と対応するイベント設定へ反映する。
				 */
				public void onProgressChanged(SeekBar b, int x, boolean u) {
					t.setText(names[n] + "  " + x + "%");
					switch (n) {
						case 0 :
							m.flockPercent = x;
							break;
						case 1 :
							m.wildPercent = x;
							break;
						case 2 :
							m.hiddenPercent = x;
							break;
						case 3 :
							m.shinyPercent = x;
							break;
					}
				}
			});
		}
		add("強制実行メニュー", this::events);
		add("独立TEST画面", () -> startActivity(new Intent(this, DebugActivity.class)));
	}

	/**
	 * 通常色と色違いを分けて発見数・捕獲数を表示する。
	 */
	void dex() {
		base("ポケモンずかん", "dex", true);
		for (int i = 0; i < 3; i++) {
			line(String.format(Locale.JAPAN, "No.%04d  %s", 187 + i, Model.NAMES[i]));
			for (int v = 0; v < 2; v++) {
				LinearLayout row = new LinearLayout(this);
				row.setGravity(Gravity.CENTER_VERTICAL);
				row.addView(iconView(i * 2 + v), new LinearLayout.LayoutParams(dp(48), dp(48)));
				row.addView(text((v == 0 ? "通常" : "色違い") + "：発見 " + m.seen[i][v] + " / 捕獲 " + m.caught[i][v], 15));
				body.addView(row);
			}
		}
	}

	/**
	 * ボール在庫、きのみの給餌・栽培、野生出現に関する道具操作を表示する。
	 */
	void bag() {
		base("バッグ", "bag", true);
		for (int i = 0; i < Model.BALLS.length; i++)
			line(Model.BALLS[i] + " × " + m.stock[i]);
		add("きのみ × " + m.berries,
				() -> choose("与える相手", m.party.stream().map(Object::toString).toArray(String[]::new), i -> {
					berry(m.party.get(i));
					bag();
				}));
		add(m.berryReady == 0 ? "きのみを植える" : "きのみを収穫", () -> {
			long now = System.currentTimeMillis();
			if (m.berryReady == 0) {
				if (m.berries > 0) {
					m.berries--;
					m.berryReady = now + 300000;
				}
			} else if (now >= m.berryReady) {
				m.berries += 3;
				m.berryReady = 0;
			} else
				msg("まだ育っていません");
			s.save();
			bag();
		});
		add("あまいかおり", () -> {
			if (!w.spawn(false, false, false))
				msg("出現条件を確認");
		});
		add("むしよけスプレー（5分）", () -> {
			m.repelUntil = System.currentTimeMillis() + 300000;
			s.save();
			msg("野生イベントを抑制");
		});
	}

	/**
	 * トレーナー情報・保存・復元・初期化と冒険の記録をまとめて表示する。
	 */
	void report() {
		base("トレーナー / レポート", "report", true);
		line(m.trainer + "   活動時間：" + m.seconds / 60 + "分");
		add("トレーナー名", () -> input("名前", m.trainer, v -> {
			m.trainer = v;
			report();
		}));
		add("レポートをかく", () -> {
			s.save();
			msg(s.error.isEmpty() ? "保存しました" : s.error);
		});
		add("セーブデータ出力",
				() -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain")
						.addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "mascot-save.properties"),
						41));
		add("セーブデータ取込",
				() -> confirm("現在のデータを上書きしますか？", () -> startActivityForResult(
						new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),
						42)));
		add("画像込みﾊﾞｯｸｱｯﾌﾟ",
				() -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip")
						.addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "mascot-backup.zip"), 43));
		add("画像込み復元",
				() -> confirm("画像とセーブを復元しますか？", () -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
						.setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE), 44)));
		add("初期化", () -> confirm("手持ち・図鑑・画像を初期化しますか？", () -> {
			try {
				Path temp = s.file.resolveSibling("reset.properties");
				Model fresh = new Model(new Random());
				fresh.starter();
				fresh.save(temp);
				m.load(temp);
				Files.deleteIfExists(temp);
				w.stopEvents();
				w.actors.clear();
				for (int i = 0; i <= IconStore.LAUNCHER; i++)
					s.icons.reset(i);
				s.saveBlocked = false;
				s.save();
				try {
					s.icons.updatePinned();
				} catch (Exception ignored) {
				}
				showSettings();
			} catch (Exception e) {
				msg("初期化失敗: " + e.getMessage());
			}
		}));
		for (String l : m.log)
			line(l);
	}

	/**
	 * OSのファイル選択結果を受け取り、用途に応じて画像・セーブ・ZIPを検証して取り込む。
	 */
	@Override
	protected void onActivityResult(int req, int result, Intent data) {
		super.onActivityResult(req, result, data);
		if (result != RESULT_OK || data == null || data.getData() == null)
			return;
		try {
			// 画像込みZIPを書き出す。保存に失敗した場合は古いデータを出力しない。
			if (req == 43) {
				s.save();
				if (!s.error.isEmpty())
					throw new IOException(s.error);
				BackupArchive.write(s.file.getParent(), getContentResolver().openOutputStream(data.getData()));
				msg("画像込みバックアップ完了");
				return;
			}
			// ZIP内の全画像とセーブを検証した後に復元し、表示キャッシュを更新する。
			if (req == 44) {
				Map<String, byte[]> entries = BackupArchive.read(getContentResolver().openInputStream(data.getData()));
				IconStore.validateBackup(entries);
				BackupArchive.restore(s.file.getParent(), entries);
				m.load(s.file);
				s.saveBlocked = false;
				w.stopEvents();
				w.actors.clear();
				w.sync();
				s.icons.invalidate();
				try {
					s.icons.updatePinned();
				} catch (Exception ignored) {
				}
				showSettings();
				msg("画像込み復元完了");
				return;
			}
			// 画像選択の要求番号から保存枠を決め、ホーム画像だけショートカットも更新する。
			if (req >= 100 && req <= 106) {
				int key = req - 100;
				s.icons.importImage(key, data.getData());
				if (key == IconStore.LAUNCHER)
					try {
						s.icons.updatePinned();
					} catch (Exception ignored) {
					}
				iconSettings();
				msg("画像を保存しました");
				return;
			}
			// 従来形式のセーブ単体出力。画像は含めない。
			if (req == 41) {
				s.save();
				if (!s.error.isEmpty())
					throw new IOException(s.error);
				try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
					if (out == null)
						throw new IOException("保存先を開けません");
					Files.copy(s.file, out);
				}
			}
			// 従来形式の取込は一時ファイルで検証し、現在の手持ちは検証後に置き換える。
			if (req == 42) {
				Path temp = s.file.resolveSibling("import.properties");
				try (InputStream in = getContentResolver().openInputStream(data.getData())) {
					if (in == null)
						throw new IOException("ファイルを開けません");
					try (OutputStream out = Files.newOutputStream(temp)) {
						byte[] buffer = new byte[8192];
						int length, total = 0;
						while ((length = in.read(buffer)) != -1) {
							total += length;
							if (total > BackupArchive.MAX_ENTRY)
								throw new IOException("セーブの容量上限を超えています");
							out.write(buffer, 0, length);
						}
					}
				}
				Properties props = new Properties();
				try (Reader r = Files.newBufferedReader(temp)) {
					props.load(r);
				}
				if (!props.containsKey("party.count") || !props.containsKey("box.count"))
					throw new IOException("対応するセーブではありません");
				Model verify = new Model(new Random());
				verify.load(temp);
				w.stopEvents();
				w.actors.clear();
				m.load(temp);
				s.saveBlocked = false;
				s.save();
				Files.deleteIfExists(temp);
				showSettings();
			}
			msg("完了");
		} catch (Exception e) {
			msg("失敗: " + e.getMessage());
		}
	}

	/**
	 * 画像枠ごとの変更・標準復帰と、ホーム用ショートカットの操作を表示する。
	 */
	void iconSettings() {
		base("アイコン設定", "icons", true);
		line("任意の画像を選択できます。端末内に保存し、通信なしで表示します。\nキャラクター本体のアニメーションは変更しません。");
		for (int k = 0; k <= IconStore.LAUNCHER; k++) {
			final int key = k;
			LinearLayout row = new LinearLayout(this);
			row.setGravity(Gravity.CENTER_VERTICAL);
			row.addView(iconView(key), new LinearLayout.LayoutParams(dp(54), dp(54)));
			String label = key == IconStore.LAUNCHER
					? "ホーム用アイコン"
					: Model.NAMES[key / 2] + (key % 2 == 1 ? "（色違い）" : "（通常）");
			LinearLayout col = new LinearLayout(this);
			col.setOrientation(LinearLayout.VERTICAL);
			col.addView(text(label + (s.icons.get(key) == null ? " / 標準" : " / 変更済"), 15));
			LinearLayout buttons = new LinearLayout(this);
			buttons.addView(
					button("画像選択",
							() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
									.addCategory(Intent.CATEGORY_OPENABLE), 100 + key)),
					new LinearLayout.LayoutParams(0, -2, 1));
			buttons.addView(button("標準に戻す", () -> {
				s.icons.reset(key);
				if (key == IconStore.LAUNCHER)
					try {
						s.icons.updatePinned();
					} catch (Exception ignored) {
					}
				iconSettings();
			}), new LinearLayout.LayoutParams(0, -2, 1));
			col.addView(buttons);
			row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
			body.addView(row);
		}
		line("ホーム用アイコンはショートカットとして追加します。元のアプリアイコンは変更しません。");
		add("ホームにアイコンを追加 / 更新", () -> {
			try {
				if (s.icons.updatePinned()) {
					msg("更新を依頼しました");
				} else if (s.icons.pin()) {
					msg("ホーム画面の追加確認に従ってください");
				} else
					msg("このホームアプリではショートカット追加に対応していません");
			} catch (Exception e) {
				msg("追加できません: " + e.getMessage());
			}
		});
	}

	/**
	 * 種別・色違いの一覧アイコンとホーム用ショートカットを個別に変更。
	 */
	View iconView(int key) {
		return new View(this) {

			/**
			 * 現在の状態を描画する。表示内容に応じた画像や代替描画を選択する。
			 */
			@Override
			protected void onDraw(Canvas c) {
				super.onDraw(c);
				Bitmap b = s.icons.get(key);
				if (b != null) {
					IconStore.draw(c, b, getWidth(), getHeight());
					return;
				}
				if (key == IconStore.LAUNCHER) {
					android.graphics.drawable.Drawable d = getDrawable(R.drawable.mascot_icon);
					if (d != null) {
						d.setBounds(0, 0, getWidth(), getHeight());
						d.draw(c);
					}
					return;
				}
				Model.Pokemon p = new Model.Pokemon(key / 2, key % 2 == 1, true, "", new Random(0));
				Art.mascot(c, new World.Actor(p, false, false, 0, 0, World.State.IDLE), getWidth() / 2f,
						getHeight() * .8f, Math.min(getWidth(), getHeight()));
			}
		};
	}

	/**
	 * 重ね合わせ権限を確認し、画面からの明示操作で常駐サービスを開始する。
	 */
	void startOverlay() {
		if (!Settings.canDrawOverlays(this)) {
			startActivity(
					new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
			msg("許可後にもう一度開始してください");
			return;
		}
		if (Build.VERSION.SDK_INT >= 33
				&& checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
			requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9);
		try {
			startForegroundService(new Intent(this, OverlayService.class));
			msg("常駐開始");
		} catch (Exception e) {
			msg("開始できません: " + e.getMessage());
		}
	}

	/**
	 * 密度非依存の指定値を端末のピクセル値へ変換する。
	 */
	int dp(float n) {
		return (int) (n * getResources().getDisplayMetrics().density + .5f);
	}

	/**
	 * ページ共通の見出し・戻る操作・本文領域を作成し、画面端の余白を確保する。
	 */
	void base(String title, String key, boolean scroll) {
		page = key;
		root = new LinearLayout(this);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setBackgroundColor(0xfff5f5e9);
		root.setPadding(dp(12), dp(8), dp(12), dp(8));
		setContentView(root);
		root.setOnApplyWindowInsetsListener((v, i) -> {
			int top = i.getSystemWindowInsetTop(), bottom = i.getSystemWindowInsetBottom();
			root.setPadding(dp(12), top + dp(8), dp(12), bottom + dp(8));
			return i;
		});
		root.requestApplyInsets();
		TextView t = text(title, 22);
		t.setTextColor(0xff35503a);
		root.addView(t);
		if (!key.equals("settings"))
			root.addView(button("◀ もどる", this::showSettings));
		body = new LinearLayout(this);
		body.setOrientation(LinearLayout.VERTICAL);
		if (scroll) {
			ScrollView sc = new ScrollView(this);
			sc.addView(body);
			root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
		} else
			root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
	}

	/**
	 * 見出しや説明文に使うTextViewの文字色・サイズ・余白を統一する。
	 */
	TextView text(String msg, int size) {
		TextView t = new TextView(this);
		t.setText(msg);
		t.setTextSize(size);
		t.setTextColor(0xff283b2d);
		t.setPadding(dp(4), dp(6), dp(4), dp(6));
		return t;
	}

	/**
	 * 共通のボタンを作成し、押下時の処理を登録する。
	 */
	Button button(String label, Runnable action) {
		Button b = new Button(this);
		b.setAllCaps(false);
		b.setText(label);
		b.setTextColor(0xff283b2d);
		b.setOnClickListener(v -> action.run());
		return b;
	}

	/**
	 * 現在の本文領域へ操作ボタンを追加する。
	 */
	void add(String label, Runnable r) {
		body.addView(button(label, r));
	}

	/**
	 * 現在の本文領域へ説明文や記録を追加する。
	 */
	void line(String label) {
		body.addView(text(label, 15));
	}

	/**
	 * ON/OFF設定を表示し、変更内容をモデルと保存データへ反映する。
	 */
	void toggle(String label, boolean value, java.util.function.Consumer<Boolean> change) {
		Switch sw = new Switch(this);
		sw.setText(label);
		sw.setChecked(value);
		sw.setPadding(dp(4), dp(6), dp(4), dp(6));
		sw.setOnCheckedChangeListener((b, on) -> {
			change.accept(on);
			s.save();
		});
		body.addView(sw);
	}

	/**
	 * 選択メニューを表示し、選択番号を呼出元の処理へ渡す。
	 */
	void choose(String title, String[] options, java.util.function.IntConsumer f) {
		new AlertDialog.Builder(this).setTitle(title).setItems(options, (d, i) -> f.accept(i))
				.setNegativeButton("もどる", null).show();
	}

	/**
	 * 操作結果や入力エラーを短い通知で伝える。
	 */
	void msg(String text) {
		Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
	}

	/**
	 * 取り消せない変更の前に確認画面を表示し、同意された場合だけ実行する。
	 */
	void confirm(String title, Runnable action) {
		new AlertDialog.Builder(this).setTitle(title).setNegativeButton("やめる", null)
				.setPositiveButton("はい", (d, i) -> action.run()).show();
	}

	/**
	 * 名前を入力し、共通ルールで正規化・検証してから保存する。不正な場合は再入力を促す。
	 */
	void input(String title, String current, java.util.function.Consumer<String> f) {
		EditText e = new EditText(this);
		e.setSingleLine(true);
		e.setText(current);
		new AlertDialog.Builder(this).setTitle(title).setView(e).setNegativeButton("もどる", null)
				.setPositiveButton("決定", (d, i) -> {
					try {
						String x = InputRules.name(e.getText().toString());
						f.accept(x);
						s.save();
					} catch (IllegalArgumentException ex) {
						msg(ex.getMessage());
						input(title, e.getText().toString(), f);
					}
				}).show();
	}
}

