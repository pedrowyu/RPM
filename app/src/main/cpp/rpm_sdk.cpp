// Ponte entre o RPM (Kotlin) e o SDK oficial do Discord (C++).
// Tudo roda numa única thread do lado do Kotlin (SdkOficial), inclusive o RunCallbacks.
#include <jni.h>
#include <memory>
#include <optional>
#include <string>

#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

static JavaVM* gVm = nullptr;
static jclass gPonte = nullptr;
static jmethodID gEvento = nullptr;
static std::shared_ptr<discordpp::Client> gClient;
static uint64_t gAppId = 0;

static jstring utf8(JNIEnv* env, const std::string& s) {
    // NewStringUTF não aceita emoji (UTF-8 de 4 bytes); monta via String(byte[], "UTF-8").
    jbyteArray bytes = env->NewByteArray((jsize)s.size());
    env->SetByteArrayRegion(bytes, 0, (jsize)s.size(), (const jbyte*)s.data());
    jclass str = env->FindClass("java/lang/String");
    jmethodID ctor = env->GetMethodID(str, "<init>", "([BLjava/lang/String;)V");
    jstring cs = env->NewStringUTF("UTF-8");
    auto r = (jstring)env->NewObject(str, ctor, bytes, cs);
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(cs);
    env->DeleteLocalRef(str);
    return r;
}

static void evento(const std::string& tipo, const std::string& a, const std::string& b = "") {
    if (!gVm || !gPonte) return;
    JNIEnv* env = nullptr;
    if (gVm->GetEnv((void**)&env, JNI_VERSION_1_6) != JNI_OK) {
        if (gVm->AttachCurrentThread(&env, nullptr) != JNI_OK) return;
    }
    jstring jt = utf8(env, tipo), ja = utf8(env, a), jb = utf8(env, b);
    env->CallStaticVoidMethod(gPonte, gEvento, jt, ja, jb);
    if (env->ExceptionCheck()) env->ExceptionClear();
    env->DeleteLocalRef(jt);
    env->DeleteLocalRef(ja);
    env->DeleteLocalRef(jb);
}

static std::string texto(JNIEnv* env, jbyteArray arr) {
    if (!arr) return "";
    jsize n = env->GetArrayLength(arr);
    std::string s(n, '\0');
    env->GetByteArrayRegion(arr, 0, n, (jbyte*)s.data());
    return s;
}

static std::optional<std::string> opcional(JNIEnv* env, jbyteArray arr) {
    std::string s = texto(env, arr);
    if (s.empty()) return std::nullopt;
    return s;
}

extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) {
    gVm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv((void**)&env, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass c = env->FindClass("com/pedrowyu/rpm/sdk/SdkNative");
    gPonte = (jclass)env->NewGlobalRef(c);
    gEvento = env->GetStaticMethodID(gPonte, "onEvento", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    return JNI_VERSION_1_6;
}

static void conectarCom(const std::string& access) {
    gClient->UpdateToken(discordpp::AuthorizationTokenType::Bearer, access, [](discordpp::ClientResult r) {
        if (r.Successful()) gClient->Connect();
        else evento("erro", "token recusado", r.ToString());
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_pedrowyu_rpm_sdk_SdkNative_iniciar(JNIEnv*, jclass, jlong appId) {
    if (gClient) return;
    gAppId = (uint64_t)appId;
    gClient = std::make_shared<discordpp::Client>();
    gClient->SetApplicationId(gAppId);
    gClient->SetStatusChangedCallback(
      [](discordpp::Client::Status s, discordpp::Client::Error e, int32_t det) {
          evento("status", discordpp::Client::StatusToString(s),
                 e == discordpp::Client::Error::None ? "" :
                 discordpp::Client::ErrorToString(e) + " (" + std::to_string(det) + ")");
      });
}

extern "C" JNIEXPORT void JNICALL
Java_com_pedrowyu_rpm_sdk_SdkNative_entrar(JNIEnv*, jclass) {
    if (!gClient) return;
    auto verificador = gClient->CreateAuthorizationCodeVerifier();
    discordpp::AuthorizationArgs args{};
    args.SetClientId(gAppId);
    args.SetScopes(discordpp::Client::GetDefaultPresenceScopes());
    args.SetCodeChallenge(verificador.Challenge());
    gClient->Authorize(args, [verificador](discordpp::ClientResult r, std::string code, std::string redirect) {
        if (!r.Successful()) { evento("erro", "autorização", r.ToString()); return; }
        gClient->GetToken(gAppId, code, verificador.Verifier(), redirect,
          [](discordpp::ClientResult r2, std::string access, std::string refresh,
             discordpp::AuthorizationTokenType, int32_t, std::string) {
              if (!r2.Successful()) { evento("erro", "troca do código", r2.ToString()); return; }
              evento("token", access, refresh);
              conectarCom(access);
          });
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_pedrowyu_rpm_sdk_SdkNative_conectar(JNIEnv* env, jclass, jbyteArray access) {
    if (gClient) conectarCom(texto(env, access));
}

extern "C" JNIEXPORT void JNICALL
Java_com_pedrowyu_rpm_sdk_SdkNative_rodar(JNIEnv*, jclass) {
    discordpp::RunCallbacks();
}

extern "C" JNIEXPORT void JNICALL
Java_com_pedrowyu_rpm_sdk_SdkNative_atividade(
    JNIEnv* env, jclass, jbyteArray nome, jint tipo, jbyteArray detalhes, jbyteArray estado,
    jbyteArray imagem, jbyteArray textoImagem, jlong inicioMs, jbyteArray botao, jbyteArray botaoUrl) {
    if (!gClient) return;
    discordpp::Activity a{};
    std::string n = texto(env, nome);
    if (!n.empty()) a.SetName(n);
    a.SetType((discordpp::ActivityTypes)tipo);
    a.SetDetails(opcional(env, detalhes));
    a.SetState(opcional(env, estado));
    auto img = opcional(env, imagem);
    if (img) {
        discordpp::ActivityAssets assets{};
        assets.SetLargeImage(img);
        assets.SetLargeText(opcional(env, textoImagem));
        a.SetAssets(assets);
    }
    if (inicioMs > 0) {
        discordpp::ActivityTimestamps ts{};
        ts.SetStart((uint64_t)inicioMs);
        a.SetTimestamps(ts);
    }
    auto label = opcional(env, botao);
    auto url = opcional(env, botaoUrl);
    if (label && url) {
        discordpp::ActivityButton b{};
        b.SetLabel(*label);
        b.SetUrl(*url);
        a.AddButton(b);
    }
    gClient->UpdateRichPresence(a, [](discordpp::ClientResult r) {
        evento("presenca", r.Successful() ? "ok" : "erro", r.Successful() ? "" : r.ToString());
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_pedrowyu_rpm_sdk_SdkNative_limpar(JNIEnv*, jclass) {
    if (gClient) gClient->ClearRichPresence();
}
