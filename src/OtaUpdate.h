#pragma once
#include <HTTPClient.h>
#include <Update.h>
#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <esp_ota_ops.h>
#include <mbedtls/pk.h>
#include <mbedtls/sha256.h>
#include "DashboardWiFiCredentials.h"
#include "OtaManifest.h"
#include "version.h"

#define OTA_BASE_URL "https://raw.githubusercontent.com/Tamazawa/ESP32-GT7-Dashboard/main/"

#if defined(DISPLAY_PANEL_2432S024)
#define OTA_BOARD "2432s024"
#elif defined(DISPLAY_PANEL_2432S032)
#define OTA_BOARD "2432s032"
#elif defined(DISPLAY_PANEL_3248S035)
#define OTA_BOARD "3248s035"
#elif defined(DISPLAY_PANEL_8048S043)
#define OTA_BOARD "8048s043"
#elif defined(DISPLAY_PANEL_8048S050)
#define OTA_BOARD "8048s050"
#elif defined(DISPLAY_PANEL_8048S070)
#define OTA_BOARD "8048s070"
#elif defined(DISPLAY_PANEL_ST7789)
#define OTA_BOARD "st7789"
#else
#define OTA_BOARD "ili9341"
#endif

// The server certificate is not checked: certificates stored in a device expire. Instead the list of
// files is signed, and the firmware must match the size and SHA-256 in that list. Only the holder of
// the private key can make an update that is accepted, whoever delivers it.
static const char OTA_PUBLIC_KEY[] =
    "-----BEGIN PUBLIC KEY-----\n"
    "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEbOtc4ZIpTYmRGhPujjKZf3pZjnjE\n"
    "pBmbt8olZQ29aCvZPPqGrIfbPJerArWskG6uxqNKIv7ho1gLoZ690/sycg==\n"
    "-----END PUBLIC KEY-----\n";

// A new firmware has to run for a few seconds before it is kept. If it crashes, the previous one returns.
extern "C" bool verifyRollbackLater() { return true; }

class OtaUpdate {
public:
    enum class State : uint8_t { Busy, UpToDate, Available, Installing, Done, Failed };
    volatile State state = State::Busy;
    volatile int progress = 0;
    const char *volatile error = "";
    const char *newVersion() const { return manifest.version; }

    void check() { start(checkTask); }
    void install() { progress = 0; start(installTask, State::Installing); }

    static void keepThisFirmware() { esp_ota_mark_app_valid_cancel_rollback(); }

private:
    OtaManifest manifest;

    // TLS needs more stack than the Arduino loop has.
    void start(TaskFunction_t task, State next = State::Busy) {
        state = next;
        if (xTaskCreatePinnedToCore(task, "ota", 12288, this, 1, nullptr, 0) != pdPASS) fail("Not enough memory");
    }
    static void checkTask(void *self) { static_cast<OtaUpdate *>(self)->runCheck(); vTaskDelete(nullptr); }
    static void installTask(void *self) { static_cast<OtaUpdate *>(self)->runInstall(); vTaskDelete(nullptr); }
    void fail(const char *why) { error = why; state = State::Failed; }

    void runCheck() {
        if (!esp_ota_get_next_update_partition(nullptr)) return fail("Install once by USB first");
        WiFi.mode(WIFI_STA);
        if (!dashboardHasSavedWifi()) return fail("Set up Wi-Fi with DIRECT GT7 first");
        WiFi.begin();
        for (int i = 0; WiFi.status() != WL_CONNECTED; ++i) {
            if (i == 200) return fail("No Wi-Fi connection");
            delay(100);
        }
        WiFiClientSecure client;
        client.setInsecure();
        HTTPClient http;
        http.setTimeout(10000);
        if (!http.begin(client, String(OTA_BASE_URL) + (strchr(GT7_DASH_VERSION, '-') ? "ota-test/ota.txt" : "installer/ota.txt"))) return fail("No connection to GitHub");
        const int code = http.GET();
        if (code == 404) return fail("No updates published yet");
        if (code != 200) return fail("No connection to GitHub");
        if (http.getSize() > 4096) return fail("Update list is not valid");
        const String text = http.getString();
        http.end();
        if (!manifest.parse(text.c_str(), OTA_BOARD) || !signatureValid(text.c_str())) return fail("Update list is not valid");
        state = OtaManifest::newer(manifest.version, GT7_DASH_VERSION) ? State::Available : State::UpToDate;
    }

    bool signatureValid(const char *text) const {
        uint8_t hash[32];
        mbedtls_sha256_ret(reinterpret_cast<const uint8_t *>(text), manifest.signedLength, hash, 0);
        mbedtls_pk_context key;
        mbedtls_pk_init(&key);
        const bool valid = mbedtls_pk_parse_public_key(&key, reinterpret_cast<const uint8_t *>(OTA_PUBLIC_KEY), sizeof(OTA_PUBLIC_KEY)) == 0 &&
            mbedtls_pk_verify(&key, MBEDTLS_MD_SHA256, hash, sizeof(hash), manifest.signature, manifest.signatureLength) == 0;
        mbedtls_pk_free(&key);
        return valid;
    }

    void runInstall() {
        WiFiClientSecure client;
        client.setInsecure();
        HTTPClient http;
        http.setTimeout(15000);
        if (!http.begin(client, String(OTA_BASE_URL) + manifest.path) || http.GET() != 200) return fail("Download failed");
        if (http.getSize() != static_cast<int>(manifest.size)) return fail("File does not match, try later");
        if (!Update.begin(manifest.size)) return fail("Not enough space");
        mbedtls_sha256_context sha;
        mbedtls_sha256_init(&sha);
        mbedtls_sha256_starts_ret(&sha, 0);
        static uint8_t buffer[2048];
        uint32_t done = 0, lastData = millis();
        bool written = true;
        while (done < manifest.size && written && millis() - lastData < 15000) {
            const int count = client.available() > 0
                ? client.read(buffer, min<uint32_t>(sizeof(buffer), manifest.size - done)) : 0;
            if (count <= 0) { if (!client.connected() && !client.available()) break; delay(5); continue; }
            lastData = millis();
            mbedtls_sha256_update_ret(&sha, buffer, count);
            written = Update.write(buffer, count) == static_cast<size_t>(count);
            done += count;
            progress = static_cast<int>(uint64_t(done) * 100 / manifest.size);
        }
        uint8_t hash[32];
        mbedtls_sha256_finish_ret(&sha, hash);
        mbedtls_sha256_free(&sha);
        if (done != manifest.size || !written) { Update.abort(); return fail(written ? "Download interrupted" : "Writing failed"); }
        if (memcmp(hash, manifest.sha256, sizeof(hash)) != 0) { Update.abort(); return fail("File does not match, try later"); }
        // The new firmware becomes the one to start only here.
        if (!Update.end(true)) return fail("Writing failed");
        state = State::Done;
    }
};
