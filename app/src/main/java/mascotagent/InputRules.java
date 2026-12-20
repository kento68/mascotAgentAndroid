package mascotagent;

/**
 * 名前入力を画面・保存データ読込の両方で検証する共通ルール。
 */
final class InputRules {

	/**
	 * 共通の検証メソッドだけを使用するため、インスタンス生成を禁止する。
	 */
	private InputRules() {
	}

	// ------------------------------------------------------------
	// 処理概要：入力値を保存前に正規化する
	// 目的 ：全角英数字・空白の表記ゆれと不正文字の保存を防止する
	// 注意点 ：ポケモン名のカタカナと日本語は原作表記を維持する
	// ------------------------------------------------------------
	static String name(String value) {
		if (value == null)
			throw new IllegalArgumentException("名前を入力してください");
		StringBuilder normalized = new StringBuilder();
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c == '\u3000')
				c = ' ';
			if (c >= '\uff01' && c <= '\uff5e')
				c -= 0xfee0;
			if (Character.isISOControl(c) || Character.isSurrogate(c) || Character.getType(c) == Character.FORMAT
					|| "<>\"'`\\;&|".indexOf(c) >= 0)
				throw new IllegalArgumentException("名前に使用できない文字が含まれています");
			if (Character.isWhitespace(c) || Character.isSpaceChar(c))
				c = ' ';
			normalized.append(c);
		}
		String result = normalized.toString().trim().replaceAll(" +", " ");
		if (result.isEmpty() || result.length() > 40)
			throw new IllegalArgumentException("名前は1～40文字で入力してください");
		return result;
	}
}

