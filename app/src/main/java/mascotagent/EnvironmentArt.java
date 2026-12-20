package mascotagent;

import java.time.*;

import android.graphics.*;
import android.os.SystemClock;

/**
 * 端末日時だけで昼夜・季節・擬似天候を描画する。位置情報・天気APIは使わない。
 */
final class EnvironmentArt {

	/**
	 * 端末日時に対応した背景と擬似天候を描画する。外部通信は行わない。
	 */
	static void draw(Canvas canvas, int width, int height, Model model) {
		LocalDateTime now = LocalDateTime.now();
		int hour = now.getHour(), month = now.getMonthValue();
		boolean night = hour < 6 || hour >= 19;
		int ground = month >= 3 && month <= 5
				? 0xffbad59c
				: month >= 6 && month <= 8 ? 0xff91bd7c : month >= 9 && month <= 11 ? 0xffc7aa75 : 0xffdbe1de;
		canvas.drawColor(night ? 0xff536478 : 0xffdce8d5);
		Art.rect(canvas, 0, height * .88f, width, height, night ? 0xff596e69 : ground);
		String weather = model.weather;
		if ("自動".equals(weather)) {
			int index = Math.floorMod(now.toLocalDate().hashCode() + hour / 3, 5);
			weather = index == 0 ? (month == 12 || month <= 2 ? "ゆき" : "あめ") : index == 1 ? "くもり" : "はれ";
		}
		if ("くもり".equals(weather))
			Art.rect(canvas, 0, 0, width, height * .88f, 0x224f5968);
		if ("あめ".equals(weather) || "ゆき".equals(weather)) {
			double time = SystemClock.uptimeMillis() / 1000.;
			boolean snow = "ゆき".equals(weather);
			for (int i = 0; i < 24; i++) {
				float x = (float) ((i * .618033 % 1) * width),
						y = (float) ((time * (snow ? .06 : .4) + i * .137) % 1) * height;
				Art.rect(canvas, x, y, x + (snow ? 4 : 2), y + (snow ? 4 : 12), snow ? 0xccffffff : 0x887b9fc7);
			}
		}
	}
}

