package com.windinput.ime.panels

import com.windinput.ime.keyboard.setHapticClick
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.windinput.ime.core.EngineCmd
import com.windinput.ime.core.UiEvent
import com.windinput.ime.keyboard.InputWindow
import com.windinput.ime.keyboard.Palette
import com.windinput.ime.keyboard.PanelIcon

/**
 * 快捷功能面板：主流输入法「更多」页的形态——**4 列图标格子**。切方案在「键盘」格打开的
 * 键盘选择面板（[KeyboardSelectWindow]）里，此前顶上那行方案分段选择器已由它取代。
 *
 * 格子统一：上图标、下文字、等宽等高，开关类格子用强调色表示"开着"。搜狗/百度/Gboard
 * 的功能页都是这一套，用户不用学。此前是三段标签 + 大小不一的文字 chip，看着像设置页
 * 而不是键盘面板。
 *
 * **界面完全由本端定义，不镜像桌面菜单树。** Rust 侧只提供 [EngineCmd]（能调到什么）与
 * [UiEvent.Status]（当前是什么），排布与命名归这里。开关的**显示态一律来自引擎推送**
 * （[updateStatus]），本地不记一份：方案切换会改写模式短称，密码框会强制英文，
 * 都发生在引擎内部，本地自记必然漂移。
 */
class QuickPanelWindow(
    private val listener: Listener,
) : InputWindow() {

    interface Listener {
        fun onQuickCommand(cmd: EngineCmd)

        /** 打开某个面板（表情/剪贴板/文本编辑/键盘选择） */
        fun onOpenPanel(target: Target)

        fun onOpenSettings()

        fun onBackToKeyboard()

        fun onHideKeyboard()

        /** 弹系统输入法选择器 */
        fun onSwitchInputMethod()

        /** 系统里有没有可转发的语音输入法（没有就不摆入口，免得点不通） */
        fun voiceInputAvailable(): Boolean

        /** 切到系统语音输入法 */
        fun onVoiceInput()

        /** 用户手动开的无痕（本次键盘服务内有效，不落盘） */
        fun incognito(): Boolean

        /** 当前输入框自己要求无痕（密码框、应用置了 NO_PERSONALIZED_LEARNING），手动关不掉 */
        fun incognitoForced(): Boolean

        fun onToggleIncognito()

        /** 单手模式开着（键盘收窄靠向一侧） */
        fun oneHand(): Boolean

        /** 单手模式开关：打开到上次那一侧，再点关掉 */
        fun onToggleOneHand()

        /** 当前方案能进临时拼音（码表方案） */
        fun tempPinyinAvailable(): Boolean

        fun onTemporaryPinyin()

        fun onQuickInput()
    }

    enum class Target { EMOJI, CLIPBOARD, TEXT_EDIT, KEYBOARD_SELECT }

    internal companion object {
        const val COLUMNS = 4
        const val TILE_HEIGHT_DP = 64
        const val MIN_TILE_HEIGHT_DP = 40
        /**
         * 「简入繁出」格是否摆出来。引擎的 s2tShown 默认 false（简繁没开就不显示），所以
         * 引擎状态还没推送（null）时也不能摆：否则首次打开多出一格，状态一到又少一格
         * （首次 12 格、进一次设置回来 11 格）。
         */
        fun s2tTileVisible(s2tShown: Boolean?): Boolean = s2tShown == true
    }

    private var tileGrid: GridLayout? = null
    private var status: UiEvent.Status? = null

    override fun onCreateView(context: Context): View {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(4), dp(8))
        }

        val grid = GridLayout(context).apply { columnCount = COLUMNS }
        tileGrid = grid
        column.addView(
            grid,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        rebuildTiles(context)

        // 面板高度固定（= 条区 + 键盘），格子多了要能滚
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(column)
        }
        return PanelScaffold.build(
            context = context,
            title = "快捷功能",
            onBack = listener::onBackToKeyboard,
            content = scroll,
        )
    }

    /**
     * 引擎推送的模式真值到达：刷新开关选中态。
     *
     * 视图未创建时只存值——面板是懒创建的，首次打开时 [onCreateView] 会用这份最新值构建。
     */
    fun updateStatus(newStatus: UiEvent.Status) {
        status = newStatus
        val ctx = tileGrid?.context ?: return
        rebuildTiles(ctx)
    }

    /** 每次进入面板刷新一次：方案可能在别处（键盘快捷键/设置页）被切过 */
    override fun onAttached() = refresh()

    /**
     * 重画功能格子（临时拼音格随当前方案出没）。切方案在后台做，引擎推状态时后台任务还没收尾、
     * 方案列表还是切之前的缓存——所以后台切完（忙状态解除）时 Service 再叫一次这里。
     */
    fun refresh() {
        val ctx = tileGrid?.context ?: return
        rebuildTiles(ctx)
    }

    /** 功能格子：开关在前（带选中态），入口在后 */
    private fun rebuildTiles(context: Context) {
        val grid = tileGrid ?: return
        grid.removeAllViews()
        val st = status
        val tiles = mutableListOf<View>()
        fun add(icon: Any, label: String, selected: Boolean? = null, onClick: () -> Unit) {
            tiles += tile(context, icon, label, selected, onClick)
        }

        add("，", "中文标点", selected = st?.chinesePunct ?: true) {
            listener.onQuickCommand(EngineCmd.TogglePunct)
        }
        add("Ａ", "全角", selected = st?.fullWidth ?: false) {
            listener.onQuickCommand(EngineCmd.ToggleWidth)
        }
        // 简繁格仅在用户启用简繁功能后出现（与桌面工具栏同一判据）
        if (s2tTileVisible(st?.s2tShown)) {
            add("繁", "简入繁出", selected = st?.s2tEnabled ?: false) {
                listener.onQuickCommand(EngineCmd.ToggleS2t)
            }
        }
        // 无痕是键盘自己的状态（引擎只管「这次学不学」），选中态取本端，不等引擎推送。
        // 选中态显示**实际**是否无痕：密码框里条区亮着「🕶 无痕」，这格却灭着，就对不上了
        val forced = listener.incognitoForced()
        add(PanelIcon.Glyph.INCOGNITO, if (forced) "无痕·本框" else "无痕", selected = listener.incognito() || forced) {
            listener.onToggleIncognito()
            rebuildTiles(context)
        }
        // 临时拼音只对码表方案（五笔）有意义：拼音方案本来就在打拼音
        if (listener.tempPinyinAvailable()) {
            add("拼", "临时拼音") { listener.onTemporaryPinyin() }
        }
        add(PanelIcon.Glyph.QUICK_INPUT, "快捷输入") { listener.onQuickInput() }
        add(PanelIcon.Glyph.KEYBOARD, "键盘") { listener.onOpenPanel(Target.KEYBOARD_SELECT) }
        add(PanelIcon.Glyph.EMOJI, "表情") { listener.onOpenPanel(Target.EMOJI) }
        add(PanelIcon.Glyph.CLIPBOARD, "剪贴板") { listener.onOpenPanel(Target.CLIPBOARD) }
        add(PanelIcon.Glyph.TEXT_EDIT, "文本编辑") { listener.onOpenPanel(Target.TEXT_EDIT) }
        if (listener.voiceInputAvailable()) {
            add(PanelIcon.Glyph.MIC, "语音输入") { listener.onVoiceInput() }
        }
        add(PanelIcon.Glyph.GLOBE, "切换输入法") { listener.onSwitchInputMethod() }
        add(PanelIcon.Glyph.ONE_HAND, "单手", selected = listener.oneHand()) {
            listener.onToggleOneHand() // 选中态由 Service 改完配置后经 refresh 重画
        }
        add(PanelIcon.Glyph.COLLAPSE, "收起键盘") { listener.onHideKeyboard() }
        // 「设置」固定在最后一格：主流输入法都把它放末尾，新加的格子插在它前面，它的位置不随之变
        add(PanelIcon.Glyph.SETTINGS, "设置") { listener.onOpenSettings() }
        val heightPx = tileHeightPx(context, rows = (tiles.size + COLUMNS - 1) / COLUMNS)
        for (t in tiles) grid.addView(t, cell(context, heightPx))
    }

    /**
     * 格子高度：所有行在键盘区里一屏放下（此前固定 64dp，第三行被底边裁掉一大半，「切换输入法」
     * 「设置」只露出图标顶，而滚动条是隐藏的，用户不知道还能滑）。上限是原来的 64dp，下限 40dp
     * ——再矮图标与字就叠了，那时宁可滚动。
     */
    private fun tileHeightPx(context: Context, rows: Int): Int {
        val density = context.resources.displayMetrics.density
        val reserved = 16 * density
        val perRow = (PanelScaffold.keyboardHeightPx(context) - reserved) / rows.coerceAtLeast(1) - 6 * density
        return perRow.coerceIn(MIN_TILE_HEIGHT_DP * density, TILE_HEIGHT_DP * density).toInt()
    }

    private fun cell(context: Context, heightPx: Int) = GridLayout.LayoutParams().apply {
        val density = context.resources.displayMetrics.density
        width = 0
        height = heightPx
        columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
        setMargins(0, 0, (6 * density).toInt(), (6 * density).toInt())
    }

    /**
     * 一个格子：上图标下文字。[selected] 为 null = 纯入口（无选中态）；
     * true/false = 开关，开着用强调色实底。
     */
    private fun tile(
        context: Context,
        icon: Any,
        label: String,
        selected: Boolean?,
        onClick: () -> Unit,
    ): View {
        val density = context.resources.displayMetrics.density
        val p = Palette.current
        val on = selected == true
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = 10 * density
                setColor(if (on) p.accent else p.key)
            }
            val fg = if (on) p.onAccent else p.text
            // 矢量图标而不是 emoji：emoji 各机型长相不一、颜色写死，跟着选中态变不了色
            val size = (26 * density).toInt()
            addView(glyphOrBadge(context, icon, fg, size), LinearLayout.LayoutParams(size, size))
            addView(
                TextView(context).apply {
                    text = label
                    textSize = 11f
                    maxLines = 1
                    gravity = Gravity.CENTER
                    setTextColor(if (on) p.onAccent else p.hint)
                    setPadding(0, (2 * density).toInt(), 0, 0)
                },
            )
            setHapticClick { onClick() }
        }
    }
}

/**
 * 统一的图标视图：矢量图标直接画；本身是字符的（「，」「Ａ」「繁」…）画成同线宽的圆角方框
 * 里放字，与线条风格的矢量图标并排时看着是一套。
 */
internal fun glyphOrBadge(context: Context, icon: Any, color: Int, sizePx: Int): View {
    if (icon is PanelIcon.Glyph) {
        return PanelIcon(context).apply {
            glyph = icon
            tint = color
            scale = 0.86f
            decorative = true
        }
    }
    val density = context.resources.displayMetrics.density
    return TextView(context).apply {
        text = icon.toString()
        textSize = (sizePx / density) * 0.5f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(color)
        background = GradientDrawable().apply {
            cornerRadius = 4 * density
            setColor(android.graphics.Color.TRANSPARENT)
            setStroke((1.6f * density).toInt(), color)
        }
    }
}
