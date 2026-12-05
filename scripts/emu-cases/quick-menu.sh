# 快捷功能入口的回归，由 emu-test.sh 加载。
has_ime_node() { if ime_bounds "$1" >/dev/null; then echo yes; else echo no; fi; }

section "[62] 空闲时快捷功能入口在右侧"
reset_pad
read -r menu_left _ _ _ <<< "$(ime_bounds 快捷功能)"
check "快捷功能在右半边" "yes" "$([[ -n "$menu_left" && "$menu_left" -gt $((GEO_W / 2)) ]] && echo yes || echo no)"
check "收起键盘归入菜单" "no" "$(has_ime_node 收起键盘)"

section "[63] 快捷功能里可以访问原工具栏功能"
tap_ime 快捷功能
for item in 表情 剪贴板 文本编辑 收起键盘 设置; do
    check "面板提供 $item" "yes" "$(has_ime_node "$item")"
done
tap_ime 返回

section "[64] 候选态隐藏菜单，保留展开候选"
tap_key a
check "候选态隐藏快捷功能" "no" "$(has_ime_node 快捷功能)"
check "多候选提供展开按钮" "yes" "$(has_ime_node 展开候选)"
tap_ime 展开候选
tap_ime 返回
reset_pad
