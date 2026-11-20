#!/usr/bin/env bash
# 从仓库根 skill/ 目录生成可直接导入 AI 编程工具的技能包 dist/qqbot-sdk-skill-<版本>.zip。
# 包结构要求：SKILL.md 位于 zip 根目录，references/ 与之同级（Trae / CodeBuddy 导入格式）。
# 版本号取自 skill/SKILL.md 的「技能包版本」一行——frontmatter 只认 name/description，
# 所以版本写在正文，包名与内容同源，不会出现「文件名 2.0.0、正文教 1.2.0」。
set -euo pipefail

export LC_ALL=en_US.UTF-8 LANG=en_US.UTF-8

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC_DIR="$REPO_ROOT/skill"
OUT_DIR="$REPO_ROOT/dist"
SKILL_MD="$SRC_DIR/SKILL.md"

[ -f "$SKILL_MD" ] || { echo "错误：$SKILL_MD 不存在" >&2; exit 1; }

VERSION="$(grep -oE '技能包版本\*\*：`[^`]+`' "$SKILL_MD" | head -1 | sed -E 's/.*`([^`]+)`.*/\1/')"
if [ -z "$VERSION" ]; then
  echo "错误：没能从 SKILL.md 读到版本号，请检查「- **技能包版本**：\`x.y.z\`」这一行" >&2
  exit 1
fi

VERSIONED_ZIP="$OUT_DIR/qqbot-sdk-skill-$VERSION.zip"
ALIAS_ZIP="$OUT_DIR/qqbot-sdk-skill.zip"

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

# zip -X：不写入本机属性等额外字段，保证不同机器产出内容一致
(cd "$SRC_DIR" && zip -X -q -r "$VERSIONED_ZIP" . -x "*.DS_Store")

# 稳定别名：README/CONTRIBUTING 等文档按不带版本的名字引用，内容与版本包完全一致
cp "$VERSIONED_ZIP" "$ALIAS_ZIP"

echo "技能包版本：${VERSION}"
echo "已生成 ${VERSIONED_ZIP}"
echo "已生成 ${ALIAS_ZIP}（同一内容的稳定别名）"
unzip -l "$VERSIONED_ZIP"
