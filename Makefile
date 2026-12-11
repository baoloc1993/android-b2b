# android-b2b — thân 6 lệnh của harness cho target này. Root Makefile gọi vào đây bằng `make -C`.
# Hợp đồng: context/TECHSTACK.md §5. Biến lấy từ deployment/local/.env (không commit).

# Windows: make của scoop mặc định chạy recipe bằng cmd.exe → ép Git Bash (không lấy bash của WSL).
ifeq ($(OS),Windows_NT)
SHELL := $(firstword $(wildcard C:/PROGRA~1/Git/bin/bash.exe) bash)
endif

.PHONY: dev check test migrate deploy doctor

ROOT      := $(abspath ../../..)
ENV_FILE  := $(ROOT)/deployment/local/.env
DIST_DIR  := $(ROOT)/deployment/dist

env = $(shell grep -E '^$(1)=' $(ENV_FILE) 2>/dev/null | head -1 | cut -d= -f2- | sed -e 's/[[:space:]]*\#.*//' -e 's/[[:space:]]*$$//')

API_BASE_URL ?= $(or $(call env,API_BASE_URL),https://api.example.com/api)
ANDROID_AVD  ?= $(or $(call env,ANDROID_AVD),workshop-app-avd)
JDK17        := C:/Users/baolo/.jdks/corretto-17.0.15
# JAVA_HOME hệ thống có thể là JDK khác (máy này: 21) — target này chốt JDK 17 (TECHSTACK §1).
override JAVA_HOME := $(or $(ANDROID_B2B_JAVA_HOME),$(wildcard $(JDK17)),$(JAVA_HOME))
export JAVA_HOME

GRADLE := bash ./gradlew --console=plain -PapiBaseUrl=$(API_BASE_URL)
APP_ID := com.example.b2b
VERSION_NAME = $(shell grep -E 'versionName' app/build.gradle.kts | sed -E 's/.*"(.*)".*/\1/')

# Khởi động emulator nếu chưa có thiết bị, chờ boot xong, cài bản debug, mở app.
dev:
	@adb start-server >/dev/null
	@if ! adb devices | grep -qE 'device$$'; then \
		echo "▶ khởi động emulator $(ANDROID_AVD)…"; \
		(emulator -avd $(ANDROID_AVD) -no-snapshot-save -no-boot-anim >/dev/null 2>&1 &); \
		adb wait-for-device; \
		until [ "$$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do sleep 2; done; \
	fi
	# API_BASE_URL là hằng số biên dịch bị inline — đổi URL (production ↔ server giả) phải biên dịch lại core:network.
	$(GRADLE) :core:network:clean :app:installDebug
	adb shell am start -n $(APP_ID)/.MainActivity
	@echo "✓ app đang chạy — backend $(API_BASE_URL)"

check:
	$(GRADLE) ktlintCheck lint assembleDebug

# Smoke Compose: giữ app sau test — mặc định AGP gỡ app → mất cookie phiên (sự cố dogfood 2026-09-30).
test:
	$(GRADLE) :core:model:test testDebugUnitTest
	@if adb devices 2>/dev/null | grep -qE 'device$$'; then \
		$(GRADLE) :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true; \
	else \
		echo "(bỏ qua Compose smoke test: không có emulator — chạy make dev trước)"; \
	fi

migrate:
	@echo "không có migration (app không có DB cục bộ — ARCHITECTURE.md §6)"

# APK (phân phối trực tiếp) + AAB (Google Play, DECISIONS 2026-10-18) ký release, cùng một lần build → deployment/dist/ (vòng 7, dùng thật từ vòng 13). Keystore nằm ngoài repo, khai ở deployment/local/.env.
# Mật khẩu truyền qua BIẾN MÔI TRƯỜNG (ORG_GRADLE_PROJECT_*) và recipe có `@` — không in ra console, không nằm trong đối số tiến trình
# (reviewer pha P vòng 13, TB-1). Chỉ phát hành bản trỏ production: API_BASE_URL lạ (vd server giả 10.0.2.2) → dừng.
deploy:
	@test -n "$(call env,RELEASE_KEYSTORE_PATH)" || { echo "✗ thiếu RELEASE_KEYSTORE_PATH trong deployment/local/.env (xem context/shared/DEPLOY.md §3)"; exit 1; }
	@case "$(API_BASE_URL)" in https://api.example.com/*) ;; *) echo "✗ API_BASE_URL=$(API_BASE_URL) — bản phát hành phải trỏ https://api.example.com/api"; exit 1;; esac
	@ORG_GRADLE_PROJECT_releaseStoreFile="$(call env,RELEASE_KEYSTORE_PATH)" 		ORG_GRADLE_PROJECT_releaseStorePassword="$(call env,RELEASE_KEYSTORE_PASS)" 		ORG_GRADLE_PROJECT_releaseKeyAlias="$(call env,RELEASE_KEY_ALIAS)" 		ORG_GRADLE_PROJECT_releaseKeyPassword="$(call env,RELEASE_KEY_PASS)" 		$(GRADLE) :app:assembleRelease :app:bundleRelease
	@mkdir -p $(DIST_DIR)
	cp app/build/outputs/apk/release/app-release.apk "$(DIST_DIR)/DemoTravelB2B-$(VERSION_NAME).apk"
	cp app/build/outputs/bundle/release/app-release.aab "$(DIST_DIR)/DemoTravelB2B-$(VERSION_NAME).aab"
	@ls -1 $(DIST_DIR)

doctor:
	@ok=1; \
	if [ -n "$$JAVA_HOME" ] && "$$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"17'; then echo "✓ JDK 17 ($$JAVA_HOME)"; else echo "✗ thiếu JDK 17 — đặt JAVA_HOME"; ok=0; fi; \
	if [ -n "$$ANDROID_HOME" ] && [ -d "$$ANDROID_HOME/platforms" ]; then echo "✓ Android SDK ($$ANDROID_HOME)"; else echo "✗ thiếu ANDROID_HOME"; ok=0; fi; \
	if emulator -list-avds 2>/dev/null | tr -d '\r' | grep -qx "$(ANDROID_AVD)"; then echo "✓ AVD $(ANDROID_AVD)"; else echo "✗ không thấy AVD $(ANDROID_AVD)"; ok=0; fi; \
	if adb devices 2>/dev/null | grep -qE 'device$$'; then echo "✓ adb thấy thiết bị"; else echo "· chưa có thiết bị chạy (make dev sẽ bật emulator)"; fi; \
	if [ -f "$(ENV_FILE)" ]; then echo "✓ có deployment/local/.env"; else echo "✗ thiếu deployment/local/.env (copy từ deployment/.env.example)"; ok=0; fi; \
	for v in TEST_AGENCY TEST_PASSWORD; do \
		if grep -qE "^$$v=[^[:space:]#]" "$(ENV_FILE)" 2>/dev/null; then echo "✓ $$v đã điền"; else echo "✗ $$v chưa điền (dogfood cần)"; ok=0; fi; \
	done; \
	code=$$(curl -s -o /dev/null -w '%{http_code}' -m 15 "$(API_BASE_URL)/agent-account/me/permissions"); \
	if [ "$$code" = "401" ]; then echo "✓ backend sống ($(API_BASE_URL) → 401 khi chưa đăng nhập)"; else echo "✗ backend trả $$code ($(API_BASE_URL))"; ok=0; fi; \
	[ $$ok = 1 ] && echo "doctor: OK" || { echo "doctor: còn thiếu"; exit 1; }
