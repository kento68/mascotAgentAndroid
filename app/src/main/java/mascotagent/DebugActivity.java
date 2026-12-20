package mascotagent;

import java.util.*;

import android.app.*;
import android.graphics.Canvas;
import android.os.*;
import android.view.*;
import android.widget.*;

/**
 * 通常のSessionへ接続しない試験専用画面。終了時にすべての仮データを破棄する。
 */
public final class DebugActivity extends Activity {

	final Model model = new Model(new Random(7));

	final World world = new World(model);

	final LinkedHashMap<String, Runnable> commands = new LinkedHashMap<>();

	final Handler handler = new Handler(Looper.getMainLooper());

	Model.Pokemon pokemon;

	View scene;

	TextView status;

	boolean active;

	final Runnable loop = new Runnable() {

		/**
		 * 予約された更新を実行する。活動状態に応じて次の処理を予約する。
		 */
		public void run() {
			if (!active)
				return;
			world.tick(.05);
			scene.invalidate();
			handler.postDelayed(this, 50);
		}
	};

	/**
	 * 初期状態と画面要素を準備し、起動時の表示を構築する。
	 */
	@Override
	public void onCreate(Bundle saved) {
		super.onCreate(saved);
		// 通常Sessionを作らず、試験画面にも同じ画像を用意する。
		Art.load(getResources());
		model.events = false;
		model.enabled[0] = true;
		pokemon = model.newPokemon(0, false, true);
		model.party.add(pokemon);
		world.summon(pokemon);
		register();
		LinearLayout root = new LinearLayout(this);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setPadding(16, 32, 16, 32);
		setContentView(root);
		status = new TextView(this);
		status.setText("TEST専用：通常の保存・図鑑には記録しません");
		root.addView(status);
		Button menu = new Button(this);
		menu.setText("行動・イベントを選ぶ");
		root.addView(menu);
		menu.setOnClickListener(v -> {
			String[] labels = commands.keySet().toArray(new String[0]);
			new AlertDialog.Builder(this).setTitle("強制実行").setItems(labels, (d, i) -> {
				commands.get(labels[i]).run();
				status.setText("TEST / " + labels[i]);
			}).show();
		});
		scene = new View(this) {

			/**
			 * 現在の状態を描画する。表示内容に応じた画像や代替描画を選択する。
			 */
			@Override
			protected void onDraw(Canvas canvas) {
				canvas.drawColor(0xffdce8d5);
				for (World.Actor actor : world.actors)
					Art.mascot(canvas, actor, (float) actor.x * getWidth(), (float) actor.y * getHeight(),
							Math.min(getWidth(), getHeight()) * .2f);
			}
		};
		root.addView(scene, new LinearLayout.LayoutParams(-1, 0, 1));
	}

	/**
	 * 画面が操作可能になったため、停止していた更新・描画を再開する。
	 */
	@Override
	protected void onResume() {
		super.onResume();
		active = true;
		handler.removeCallbacks(loop);
		handler.post(loop);
	}

	/**
	 * 画面離脱に合わせて更新を止め、必要な状態を保存する。
	 */
	@Override
	protected void onPause() {
		active = false;
		handler.removeCallbacksAndMessages(null);
		super.onPause();
	}

	/**
	 * 画面またはサービスの終了時に、予約処理と保持していたリソースを解放する。
	 */
	@Override
	protected void onDestroy() {
		handler.removeCallbacksAndMessages(null);
		world.actors.clear();
		super.onDestroy();
	}

	/**
	 * 試験個体を呼び出し、強制操作の対象となる表示状態を返す。
	 */
	World.Actor actor() {
		world.summon(pokemon);
		return world.actor(pokemon);
	}

	/**
	 * 追加行動はこの登録表だけで選択メニューへ反映される。
	 */
	void register() {
		for (World.State state : World.State.values())
			if (state != World.State.FLOCK && state != World.State.HELD)
				commands.put("こうどう / " + state, () -> world.action(actor(), state));
		commands.put("引っこ抜き成功", () -> {
			World.Actor a = actor();
			world.action(a, World.State.PLANTED);
			world.hold(a, a.x, a.y - .15);
			world.drop(a);
		});
		commands.put("引っこ抜き未達", () -> {
			World.Actor a = actor();
			world.action(a, World.State.PLANTED);
			world.hold(a, a.x, a.y - .01);
			world.drop(a);
		});
		commands.put("群れ15～20匹", () -> world.flock(true));
		commands.put("土仲間", () -> world.spawn(false, false, true));
		commands.put("色違い", () -> world.spawn(true, false, true));
		commands.put("草むら", () -> world.spawn(false, true, true));
		commands.put("イベント連続", world::runAll);
		commands.put("イベント停止", world::stopEvents);
		commands.put("ボール収納", () -> world.recall(pokemon));
		commands.put("ボール呼び出し", () -> world.summon(pokemon));
		for (int value : new int[]{0, 150, 230, 255})
			commands.put("なつき度 / " + value, () -> pokemon.bond = value);
		for (int i = 0; i < Model.MOVES.length; i++) {
			final int move = i;
			commands.put("わざ / " + Model.MOVES[i].name(), () -> {
				pokemon.bond = 255;
				pokemon.assign(0, move);
				world.move(actor(), 0);
			});
		}
		commands.put("進化", () -> {
			pokemon.bond = 255;
			model.evolve(pokemon);
			world.summon(pokemon);
		});
		commands.put("進化キャンセル",
				() -> new AlertDialog.Builder(this).setMessage("姿を維持します").setPositiveButton("OK", null).show());
		commands.put("捕獲成功", () -> capture(true));
		commands.put("捕獲失敗", () -> capture(false));
	}

	/**
	 * 通常データに影響しない試験個体で、捕獲成功または飛び出し状態を表示する。
	 */
	void capture(boolean success) {
		world.stopEvents();
		world.spawn(false, false, true);
		for (World.Actor a : new ArrayList<>(world.actors))
			if (a.wild) {
				if (success)
					world.capture(a, 3);
				else
					world.action(a, World.State.FLY);
			}
	}
}

