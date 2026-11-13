#!/bin/bash
# check-entity-leak.sh — 检查 DO 是否泄漏到 dal 层之外
# 用法: ./check-entity-leak.sh <项目源码根目录>
# 示例: ./check-entity-leak.sh /path/to/ai-knowledge-server
# 支持单模块和多模块 Maven 项目
#
# 说明：
# - DO 在 Service impl 内部使用是合规的（Service → Dal 方向允许）
# - DO 在 Service 接口签名、Biz 层、Controller 层出现是违规的
# - 本脚本检测所有 dal 层之外的 DO 引用，标记 Service impl 为"可能合规"

SRC_DIR="${1:-.}"
VIOLATIONS=0
WARNINGS=0

echo "===== DO 泄漏检测 ====="
echo "项目: $SRC_DIR"

# 查找所有 DO 类名（兼容多模块：find 递归搜索所有子目录）
DO_CLASSES=$(find "$SRC_DIR" -path "*/dal/dataobject/*DO.java" -exec basename {} .java \; 2>/dev/null)

if [ -z "$DO_CLASSES" ]; then
    echo "⚠️  未找到 DO 类（路径: */dal/dataobject/*DO.java）"
    exit 0
fi
echo ""

for DO in $DO_CLASSES; do
    # 在 dal 层之外搜索 DO 的引用
    # 排除 dal 目录本身（dataobject + mapper + XML）
    # 排除 import 行（只看实际使用）
    MATCHES=$(grep -rn "\b${DO}\b" "$SRC_DIR" \
        --include="*.java" \
        | grep -v "/dal/" \
        | grep -v "^.*import.*${DO};")

    if [ -n "$MATCHES" ]; then
        # 区分违规和可能合规
        VIOLATION_MATCHES=""
        WARNING_MATCHES=""

        while IFS= read -r LINE; do
            if echo "$LINE" | grep -q 'ServiceImpl\|Service\.java'; then
                # Service impl 内部使用 DO — 可能合规，标 Warning
                WARNING_MATCHES="${WARNING_MATCHES}${LINE}\n"
            else
                # Biz/Controller/其他层使用 DO — 违规
                VIOLATION_MATCHES="${VIOLATION_MATCHES}${LINE}\n"
            fi
        done <<< "$MATCHES"

        if [ -n "$VIOLATION_MATCHES" ]; then
            echo "❌ ${DO} 泄漏到 dal 层之外:"
            echo -e "$VIOLATION_MATCHES"
            VIOLATIONS=$((VIOLATIONS + 1))
        fi

        if [ -n "$WARNING_MATCHES" ]; then
            echo "⚠️  ${DO} 在 Service 层使用（合规，接口未暴露 DO 则无需处理）:"
            echo -e "$WARNING_MATCHES"
            WARNINGS=$((WARNINGS + 1))
        fi
        echo ""
    fi
done

echo "===== 检测结果 ====="
echo "❌ 违规（DO 出现在 Biz/Controller 等）: $VIOLATIONS"
echo "⚠️  提示（DO 在 Service impl 内部使用）: $WARNINGS"
echo ""

if [ $VIOLATIONS -gt 0 ]; then
    echo "❌ 存在 DO 泄漏违规，必须修复"
    exit 1
else
    echo "✅ 无 DO 泄漏违规"
    exit 0
fi
