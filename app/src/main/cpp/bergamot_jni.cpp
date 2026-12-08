// JNI bridge to Firefox's translator engine (mozilla/translations inference/, v0.6.0), taken from Hebrew Live
// (igor-markin/hebrew-live-mobile). One BlockingService for the process; a model is a TranslationModel built from a
// marian YAML config whose paths point at the downloaded files. Calls are serialized by the Kotlin side.
#include <jni.h>
#include <android/log.h>
#include <memory>
#include <string>
#include <vector>
#include "translator/parser.h"
#include "translator/response.h"
#include "translator/response_options.h"
#include "translator/service.h"
#include "translator/translation_model.h"
#include "tensors/cpu/ruy_threads.h"

using marian::bergamot::BlockingService;
using marian::bergamot::Response;
using marian::bergamot::ResponseOptions;
using marian::bergamot::TranslationModel;

namespace {
BlockingService& service() {
    static BlockingService::Config cfg = [] {
        BlockingService::Config c;
        c.cacheSize = 0;
        c.logger.level = "off";
        return c;
    }();
    static BlockingService s(cfg);
    return s;
}

std::string str(JNIEnv* env, jstring s) {
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

void throwJava(JNIEnv* env, const char* what) {
    env->ThrowNew(env->FindClass("java/lang/RuntimeException"), what);
}
}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_markin_tirgum_NativeBergamot_load(JNIEnv* env, jobject, jstring config) {
    try {
        auto options = marian::bergamot::parseOptionsFromString(str(env, config), /*validate=*/false);
        auto* model = new std::shared_ptr<TranslationModel>(std::make_shared<TranslationModel>(options, 1));
        return reinterpret_cast<jlong>(model);
    } catch (const std::exception& e) {
        __android_log_print(ANDROID_LOG_ERROR, "bergamot", "load: %s", e.what());
        throwJava(env, e.what());
        return 0;
    }
}

// Translates every text of `texts` with one model, or through two (the first's target is the second's source:
// he→en→ru), in one batch.
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_markin_tirgum_NativeBergamot_translateMany(JNIEnv* env, jobject, jlong first, jlong second, jobjectArray texts) {
    try {
        jsize n = env->GetArrayLength(texts);
        std::vector<std::string> sources;
        sources.reserve(n);
        for (jsize i = 0; i < n; i++) {
            auto s = static_cast<jstring>(env->GetObjectArrayElement(texts, i));
            sources.push_back(str(env, s));
            env->DeleteLocalRef(s);
        }
        ResponseOptions opts;
        opts.qualityScores = false;
        opts.alignment = false;
        opts.HTML = false;
        std::vector<ResponseOptions> all(n, opts);
        std::vector<Response> out;
        auto& a = *reinterpret_cast<std::shared_ptr<TranslationModel>*>(first);
        if (second != 0) {
            auto& b = *reinterpret_cast<std::shared_ptr<TranslationModel>*>(second);
            out = service().pivotMultiple(a, b, std::move(sources), all);
        } else {
            out = service().translateMultiple(a, std::move(sources), all);
        }
        jobjectArray result = env->NewObjectArray(n, env->FindClass("java/lang/String"), nullptr);
        for (jsize i = 0; i < n && i < static_cast<jsize>(out.size()); i++) {
            jstring t = env->NewStringUTF(out[i].target.text.c_str());
            env->SetObjectArrayElement(result, i, t);
            env->DeleteLocalRef(t);
        }
        return result;
    } catch (const std::exception& e) {
        __android_log_print(ANDROID_LOG_ERROR, "bergamot", "translate: %s", e.what());
        throwJava(env, e.what());
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_markin_tirgum_NativeBergamot_free(JNIEnv*, jobject, jlong model) {
    delete reinterpret_cast<std::shared_ptr<TranslationModel>*>(model);
}

// Threads of each matrix multiply on the phone (ruy; scripts/patches/ruy-threads.patch). 1 is the engine's own.
extern "C" JNIEXPORT void JNICALL
Java_com_markin_tirgum_NativeBergamot_setThreads(JNIEnv*, jobject, jint threads) {
    marian::cpu::ruyThreads().store(threads < 1 ? 1 : threads);
}
