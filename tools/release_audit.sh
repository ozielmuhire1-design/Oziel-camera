#!/data/data/com.termux/files/usr/bin/bash

set +e
cd "$(dirname "$0")/.."

echo "======================================"
echo " OZIEL CAMERA — RELEASE SOURCE AUDIT"
echo "======================================"

echo
echo "1. ANDROID PERMISSIONS"
grep -n 'uses-permission' app/src/main/AndroidManifest.xml || true

echo
echo "2. DEPENDENCIES"
grep -nE 'implementation\(|testImplementation\(|androidTestImplementation\(' \
    app/build.gradle.kts || true

echo
echo "3. POSSIBLE HARDCODED SECRETS"
if grep -RniE \
    --exclude='*.backup' \
    --exclude='*.tflite' \
    --exclude='release_audit.sh' \
    --exclude-dir='.git' \
    '(api[_-]?key|secret[_-]?key|password|access[_-]?token)[[:space:]]*=[[:space:]]*["'\''][^"'\'']{8,}' \
    app/src tools documentation 2>/dev/null; then
    echo "REVIEW: Check the matches above manually."
else
    echo "No obvious hardcoded secrets detected."
fi

echo
echo "4. DEBUG AND TEMPORARY CODE"
grep -RniE \
    --exclude='*.backup' \
    --exclude='*.tflite' \
    'TODO|FIXME|XXX|Log\.d\(|Log\.e\(|printStackTrace\(' \
    app/src/main 2>/dev/null || true

echo
echo "5. WORKFLOW BUILD TRIGGER"
if grep -q 'workflow_dispatch:' .github/workflows/build.yml; then
    echo "Manual workflow trigger found."
else
    echo "REVIEW: Manual workflow trigger not confirmed."
fi

if grep -Eq '^[[:space:]]+(push|pull_request):' .github/workflows/build.yml; then
    echo "REVIEW: Automatic build trigger may be enabled."
else
    echo "No push/pull_request trigger found."
fi

echo
echo "6. SOURCE FILE INVENTORY"
find app/src/main -type f | sort

echo
echo "7. TEST FILE INVENTORY"
find app/src/test app/src/androidTest -type f 2>/dev/null | sort

echo
echo "8. LARGE FILES"
find . -type f \
    ! -path './.git/*' \
    ! -path './.gradle/*' \
    -size +5M -print 2>/dev/null

echo
echo "9. GIT STATUS"
git status --short

echo
echo "10. WHITESPACE VALIDATION"
git diff --check

echo
echo "AUDIT REPORT COMPLETE."
echo "Review every warning before the final release."
