// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.keyboard

data class CatalogCategory(
  val id: String,
  val label: String,
  val items: List<String>,
)

data class QwertyKeySpec(
  val lower: Char,
  val topSymbol: Char,
)

data class T9KeySpec(
  val digit: Char,
  val idleLabel: String,
  val composeLabel: String,
  val subLabel: String,
)

/**
 * Offline symbol, special-symbol, emoji, and keycap definitions (kaomoji intentionally excluded).
 */
object SymbolAndEmojiCatalog {
  val QWERTY_ROW_1: List<QwertyKeySpec> = listOf(
    QwertyKeySpec('q', '1'), QwertyKeySpec('w', '2'), QwertyKeySpec('e', '3'),
    QwertyKeySpec('r', '4'), QwertyKeySpec('t', '5'), QwertyKeySpec('y', '6'),
    QwertyKeySpec('u', '7'), QwertyKeySpec('i', '8'), QwertyKeySpec('o', '9'),
    QwertyKeySpec('p', '0'),
  )

  val QWERTY_ROW_2: List<QwertyKeySpec> = listOf(
    QwertyKeySpec('a', '~'), QwertyKeySpec('s', '!'), QwertyKeySpec('d', '@'),
    QwertyKeySpec('f', '#'), QwertyKeySpec('g', '%'), QwertyKeySpec('h', '&'),
    QwertyKeySpec('j', '*'), QwertyKeySpec('k', '('), QwertyKeySpec('l', ')'),
  )

  val QWERTY_ROW_3: List<QwertyKeySpec> = listOf(
    QwertyKeySpec('z', '-'), QwertyKeySpec('x', '_'), QwertyKeySpec('c', ':'),
    QwertyKeySpec('v', ';'), QwertyKeySpec('b', '/'), QwertyKeySpec('n', '?'),
    QwertyKeySpec('m', '!'),
  )

  val T9_KEYS: List<T9KeySpec> = listOf(
    T9KeySpec('1', "，。", "分词", "1 · '"),
    T9KeySpec('2', "ABC", "ABC", "2"),
    T9KeySpec('3', "DEF", "DEF", "3"),
    T9KeySpec('4', "GHI", "GHI", "4"),
    T9KeySpec('5', "JKL", "JKL", "5"),
    T9KeySpec('6', "MNO", "MNO", "6"),
    T9KeySpec('7', "PQRS", "PQRS", "7"),
    T9KeySpec('8', "TUV", "TUV", "8"),
    T9KeySpec('9', "WXYZ", "WXYZ", "9"),
  )

  val T9_IDLE_RAIL_PUNCTUATION: List<String> = listOf("，", "。", "？", "！", "…", "@")

  val SYMBOL_CATEGORIES: List<CatalogCategory> = listOf(
    CatalogCategory(
      id = "common",
      label = "常用",
      items = listOf("，", "。", "？", "！", "、", "：", "；", "“", "”", "（", "）", "《", "》", "…", "—", "～", "·", "@", "#", "%", "&", "*", "+", "-", "/"),
    ),
    CatalogCategory(
      id = "cn",
      label = "中文标点",
      items = listOf("，", "。", "？", "！", "、", "；", "：", "“", "”", "‘", "’", "（", "）", "【", "】", "《", "》", "〈", "〉", "「", "」", "『", "』", "—", "…", "·", "～", "﹏", "￥", "％"),
    ),
    CatalogCategory(
      id = "en",
      label = "英文半角",
      items = listOf(",", ".", "?", "!", ":", ";", "\"", "'", "`", "@", "#", "$", "%", "^", "&", "*", "(", ")", "-", "_", "+", "=", "[", "]", "{", "}", "|", "\\", "/", "<", ">", "~"),
    ),
    CatalogCategory(
      id = "special",
      label = "特殊符号",
      items = listOf("★", "☆", "✦", "✧", "✪", "✫", "❖", "◆", "◇", "●", "○", "◎", "■", "□", "▲", "△", "▼", "▽", "♥", "♡", "♠", "♣", "♦", "♪", "♫", "♬", "☀", "☁", "☂", "☃", "✓", "✔", "✕", "✖", "※", "§", "¶", "†", "‡", "№", "™", "®", "©", "℗", "℠"),
    ),
    CatalogCategory(
      id = "math",
      label = "数学单位",
      items = listOf("+", "-", "×", "÷", "=", "≠", "≈", "≡", "≤", "≥", "<", ">", "±", "∓", "∞", "√", "∛", "∑", "∏", "∫", "∮", "∂", "∇", "∵", "∴", "⊥", "∥", "∠", "⊙", "π", "°", "′", "″", "%", "‰", "℃", "℉", "￥", "$", "€", "£", "¥", "㎜", "㎝", "㎞", "㎡", "㎏"),
    ),
    CatalogCategory(
      id = "num",
      label = "数字序号",
      items = listOf("①", "②", "③", "④", "⑤", "⑥", "⑦", "⑧", "⑨", "⑩", "⒈", "⒉", "⒊", "⒋", "⒌", "⒍", "⒎", "⒏", "⒐", "⒑", "⑴", "⑵", "⑶", "⑷", "⑸", "Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ", "Ⅴ", "Ⅵ", "Ⅶ", "Ⅷ", "Ⅸ", "Ⅹ", "㈠", "㈡", "㈢", "㈣", "㈤"),
    ),
    CatalogCategory(
      id = "pinyin",
      label = "拼音注音",
      items = listOf("ā", "á", "ǎ", "à", "ē", "é", "ě", "è", "ī", "í", "ǐ", "ì", "ō", "ó", "ǒ", "ò", "ū", "ú", "ǔ", "ù", "ǖ", "ǘ", "ǚ", "ǜ", "ü", "ê", "ń", "ň", "ǹ", "ㄅ", "ㄆ", "ㄇ", "ㄈ", "ㄉ", "ㄊ", "ㄋ", "ㄌ"),
    ),
    CatalogCategory(
      id = "greek",
      label = "希腊字母",
      items = listOf("α", "β", "γ", "δ", "ε", "ζ", "η", "θ", "ι", "κ", "λ", "μ", "ν", "ξ", "ο", "π", "ρ", "σ", "τ", "υ", "φ", "χ", "ψ", "ω", "Α", "Β", "Γ", "Δ", "Θ", "Λ", "Ξ", "Π", "Σ", "Φ", "Ψ", "Ω"),
    ),
    CatalogCategory(
      id = "arrow",
      label = "箭头制表",
      items = listOf("←", "↑", "→", "↓", "↔", "↕", "↖", "↗", "↘", "↙", "⇐", "⇑", "⇒", "⇓", "⇔", "➜", "➤", "─", "━", "│", "┃", "┌", "┐", "└", "┘", "├", "┤", "┬", "┴", "┼", "╔", "╗", "╚", "╝", "╠", "╣", "╦", "╩", "╬"),
    ),
  )

  fun buildEmojiCategories(recentItems: List<String>): List<CatalogCategory> = listOf(
    CatalogCategory(
      id = "recent",
      label = "最近使用",
      items = recentItems,
    ),
    CatalogCategory(
      id = "smileys",
      label = "笑脸情绪",
      items = listOf("😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "😉", "😊", "😇", "🥰", "😍", "🤩", "😘", "😋", "😛", "😜", "🤪", "🤗", "🤭", "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑", "😶", "😏", "😒", "🙄", "😬", "😌", "😔", "😪", "😴", "😷", "🤒", "🥺", "😢", "😭", "😤", "😠", "🤯", "😳", "🥳", "😎"),
    ),
    CatalogCategory(
      id = "gestures",
      label = "手势互动",
      items = listOf("👍", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘", "🤙", "👈", "👉", "👆", "👇", "☝️", "✋", "🤚", "🖐️", "🖖", "👋", "🤝", "👏", "🙌", "👐", "🤲", "🙏", "✍️", "💪", "🫶", "👀", "🧠"),
    ),
    CatalogCategory(
      id = "food",
      label = "茶饮美食",
      items = listOf("☕", "🍵", "🧋", "🧃", "🥛", "🍺", "🍷", "🍎", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🍑", "🍒", "🥭", "🍍", "🥝", "🍅", "🥑", "🥐", "🍞", "🍜", "🍚", "🥟", "🍲", "🍣", "🍰", "🎂", "🍫", "🍬"),
    ),
    CatalogCategory(
      id = "nature",
      label = "自然动物",
      items = listOf("☀️", "🌤️", "⛅", "🌧️", "❄️", "🌈", "⭐", "🌟", "✨", "🌙", "🔥", "💧", "🌊", "🌸", "🌺", "🌻", "🌹", "🌷", "🌱", "🌿", "🍀", "🍁", "🐱", "🐶", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯", "🦁", "🐸", "🐧", "🐦", "🦋"),
    ),
    CatalogCategory(
      id = "objects",
      label = "日常物件",
      items = listOf("📱", "💻", "⌨️", "🖥️", "🔋", "💡", "🔦", "📚", "📖", "📝", "✏️", "📌", "📎", "🔑", "🔒", "🎁", "🎈", "🎉", "🎊", "🏆", "🎯", "🎵", "🎶", "📷", "⏰", "⏳", "🚗", "🚕", "🚇", "🚄", "✈️", "🚀", "🏠"),
    ),
    CatalogCategory(
      id = "marks",
      label = "爱心标记",
      items = listOf("❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💖", "💗", "💓", "💞", "💯", "💢", "💥", "💫", "💬", "💭", "✅", "☑️", "✔️", "❌", "❎", "⚠️", "🚫", "❓", "❗", "🔔", "🔕", "♻️", "🆕", "🆓", "🆗"),
    ),
  )
}
