#!/bin/bash
# check-harness.sh — Harness 编码规范扫描
# 用法: ./check-harness.sh <项目源码根目录>
# 示例: ./check-harness.sh /path/to/ai-knowledge-server
# 支持单模块和多模块 Maven 项目

SRC_DIR="${1:-.}"
ERRORS=0
WARNINGS=0

echo "===== Harness 编码规范扫描 ====="
echo "项目: $SRC_DIR"

# 检测项目结构
if [ -f "$SRC_DIR/pom.xml" ] && grep -q '<modules>' "$SRC_DIR/pom.xml" 2>/dev/null; then
    echo "结构: 多模块 Maven"
else
    echo "结构: 单模块"
fi
echo ""

# --- Critical 检查 ---

# 1. SQL 注入：Mapper XML 中出现 ${}（排除 pom.xml）
echo "--- [C] SQL 注入检查 ---"
FOUND=$(grep -rn '\${' "$SRC_DIR" --include="*.xml" --exclude="pom.xml" 2>/dev/null)
if [ -n "$FOUND" ]; then
    echo "❌ XML 中使用 \${}（存在 SQL 注入风险）:"
    echo "$FOUND"
    ERRORS=$((ERRORS + 1))
else
    echo "✅ 未发现 \${} 使用"
fi
echo ""

# 2. 跨层调用：Controller 直接注入 Mapper
echo "--- [C] 跨层调用检查 ---"
FOUND=$(grep -rn 'Mapper' "$SRC_DIR" --include="*Controller.java" 2>/dev/null)
if [ -n "$FOUND" ]; then
    echo "❌ Controller 直接引用 Mapper:"
    echo "$FOUND"
    ERRORS=$((ERRORS + 1))
else
    echo "✅ 未发现 Controller 直接调用 Mapper"
fi
echo ""

# 3. DO 暴露：Controller 方法签名含 DO
echo "--- [C] DO 暴露检查 ---"
FOUND=$(grep -rn 'DO\b' "$SRC_DIR" --include="*Controller.java" 2>/dev/null | grep -v import)
if [ -n "$FOUND" ]; then
    echo "❌ Controller 方法中出现 DO:"
    echo "$FOUND"
    ERRORS=$((ERRORS + 1))
else
    echo "✅ 未发现 Controller 暴露 DO"
fi
echo ""

# 4. 软删除过滤：有 <select> 的 Mapper XML 缺 is_deleted
echo "--- [C] 软删除过滤检查 ---"
SOFT_DELETE_ERRORS=0
# 兼容多模块：find 会递归搜索所有子目录
XML_FILES=$(find "$SRC_DIR" -name "*.xml" -path "*/mapper/*" 2>/dev/null)
if [ -n "$XML_FILES" ]; then
    for F in $XML_FILES; do
        # 检查文件是否包含 <select> 标签
        if grep -q '<select' "$F" 2>/dev/null; then
            # 检查整个文件是否包含 is_deleted
            if ! grep -q 'is_deleted' "$F" 2>/dev/null; then
                echo "❌ $(basename $F) 缺少 is_deleted = 0 过滤"
                SOFT_DELETE_ERRORS=$((SOFT_DELETE_ERRORS + 1))
            fi
        fi
    done
    if [ $SOFT_DELETE_ERRORS -eq 0 ]; then
        echo "✅ 所有 Mapper XML 包含 is_deleted 过滤"
    fi
    ERRORS=$((ERRORS + SOFT_DELETE_ERRORS))
else
    echo "⚠️  未找到 Mapper XML 文件（路径: */mapper/*.xml）"
fi
echo ""

# 5. @Autowired 检查
echo "--- [W] @Autowired 检查 ---"
FOUND=$(grep -rn '@Autowired' "$SRC_DIR" --include="*.java" 2>/dev/null)
if [ -n "$FOUND" ]; then
    echo "⚠️  使用 @Autowired（应使用 @Resource）:"
    echo "$FOUND"
    WARNINGS=$((WARNINGS + 1))
else
    echo "✅ 未发现 @Autowired"
fi
echo ""

# 6. System.out.println 检查
echo "--- [C] System.out 检查 ---"
FOUND=$(grep -rn 'System.out' "$SRC_DIR" --include="*.java" 2>/dev/null)
if [ -n "$FOUND" ]; then
    echo "❌ 使用 System.out（应使用 @Slf4j + log）:"
    echo "$FOUND"
    ERRORS=$((ERRORS + 1))
else
    echo "✅ 未发现 System.out"
fi
echo ""

# 7. 空 catch 块检查
echo "--- [C] 空 catch 块检查 ---"
FOUND=$(grep -rn 'catch.*{' "$SRC_DIR" --include="*.java" -A 1 | grep -B 1 '^\s*}$' | grep 'catch')
if [ -n "$FOUND" ]; then
    echo "❌ 发现空 catch 块:"
    echo "$FOUND"
    ERRORS=$((ERRORS + 1))
else
    echo "✅ 未发现空 catch 块"
fi
echo ""

# 8. RuntimeException 检查
echo "--- [W] RuntimeException 检查 ---"
FOUND=$(grep -rn 'new RuntimeException' "$SRC_DIR" --include="*.java" 2>/dev/null)
if [ -n "$FOUND" ]; then
    echo "⚠️  使用 RuntimeException（应使用 BusinessException）:"
    echo "$FOUND"
    WARNINGS=$((WARNINGS + 1))
else
    echo "✅ 未发现 RuntimeException"
fi
echo ""

# --- 汇总 ---
echo "===== 扫描结果 ====="
echo "🔴 Critical: $ERRORS"
echo "🟡 Warning:  $WARNINGS"
echo ""

if [ $ERRORS -gt 0 ]; then
    echo "❌ 存在 Critical 问题，必须修复"
    exit 1
else
    echo "✅ 扫描通过"
    exit 0
fi
