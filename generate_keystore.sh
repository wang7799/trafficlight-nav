#!/bin/bash
# 签名密钥生成与配置脚本
# 在有 JDK 的机器上执行此脚本，生成 keystore 并配置为 GitHub Secret
#
# 用法：
#   chmod +x generate_keystore.sh
#   ./generate_keystore.sh
#
# 前提：已安装 gh CLI 并已登录 (gh auth login)
#       已安装 JDK (keytool 命令可用)

set -e

REPO="xiaowang7799/trafficlight-nav"
KEYSTORE_FILE="release.keystore"
KEYSTORE_PASS=$(openssl rand -base64 24)
KEY_ALIAS="trafficlight-nav"
KEY_PASS=$(openssl rand -base64 24)

echo "=== 生成签名 keystore ==="
keytool -genkeypair \
    -alias "$KEY_ALIAS" \
    -keypass "$KEY_PASS" \
    -keystore "$KEYSTORE_FILE" \
    -storepass "$KEYSTORE_PASS" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=TrafficLightNav, OU=Dev, O=XingLu, L=Beijing, ST=Beijing, C=CN"

echo "=== keystore 已生成: $KEYSTORE_FILE ==="

# Base64 编码
KEYSTORE_B64=$(base64 -w 0 "$KEYSTORE_FILE")

echo "=== 配置 GitHub Secrets ==="
gh secret set ANDROID_KEYSTORE_BASE64 --repo "$REPO" --body "$KEYSTORE_B64"
gh secret set ANDROID_KEYSTORE_PASSWORD --repo "$REPO" --body "$KEYSTORE_PASS"
gh secret set ANDROID_KEY_ALIAS --repo "$REPO" --body "$KEY_ALIAS"
gh secret set ANDROID_KEY_PASSWORD --repo "$REPO" --body "$KEY_PASS"

echo "=== 完成！==="
echo "Secrets 已配置："
echo "  ANDROID_KEYSTORE_BASE64"
echo "  ANDROID_KEYSTORE_PASSWORD"
echo "  ANDROID_KEY_ALIAS"
echo "  ANDROID_KEY_PASSWORD"
echo ""
echo "下次推送 tag (v*) 时，CI 将自动构建签名 Release APK"
echo ""
echo "⚠️  请安全保管 $KEYSTORE_FILE 文件，切勿提交到 git"
echo "⚠️  请记录以下密码（本脚本不会保存）："
echo "  Keystore 密码: $KEYSTORE_PASS"
echo "  Key 密码: $KEY_PASS"
