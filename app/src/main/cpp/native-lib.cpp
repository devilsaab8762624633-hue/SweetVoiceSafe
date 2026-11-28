#include <jni.h>
#include <oboe/Oboe.h>
#include <atomic>
#include <cmath>
#include <vector>
#include <algorithm>
#include <memory>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

struct Biquad {
    float b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0;
    float z1 = 0, z2 = 0;

    float process(float in) {
        float out = in * b0 + z1;
        z1 = in * b1 + z2 - a1 * out;
        z2 = in * b2 - a2 * out;
        return out;
    }

    void setHighPass(float freq, float sampleRate, float q = 0.707f) {
        float w0 = 2.0f * static_cast<float>(M_PI) * freq / sampleRate;
        float alpha = sinf(w0) / (2.0f * q);
        float cosw0 = cosf(w0);
        float a0 = 1.0f + alpha;
        b0 = ((1.0f + cosw0) * 0.5f) / a0;
        b1 = -(1.0f + cosw0) / a0;
        b2 = ((1.0f + cosw0) * 0.5f) / a0;
        a1 = (-2.0f * cosw0) / a0;
        a2 = (1.0f - alpha) / a0;
    }

    void setLowPass(float freq, float sampleRate, float q = 0.707f) {
        float w0 = 2.0f * static_cast<float>(M_PI) * freq / sampleRate;
        float alpha = sinf(w0) / (2.0f * q);
        float cosw0 = cosf(w0);
        float a0 = 1.0f + alpha;
        b0 = ((1.0f - cosw0) * 0.5f) / a0;
        b1 = (1.0f - cosw0) / a0;
        b2 = ((1.0f - cosw0) * 0.5f) / a0;
        a1 = (-2.0f * cosw0) / a0;
        a2 = (1.0f - alpha) / a0;
    }
};

class RealTimeVoiceEngine : public oboe::AudioStreamDataCallback {
public:
    std::atomic<float> pitchRatio{1.45f};
    std::atomic<float> thinCutoffHz{200.0f};
    std::atomic<float> softCutoffHz{7800.0f};
    std::atomic<float> outputGain{1.15f};
    std::atomic<bool> bypassed{false};

    bool start() {
        oboe::AudioStreamBuilder inBuilder;
        inBuilder.setDirection(oboe::Direction::Input)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(1)
            ->setInputPreset(oboe::InputPreset::VoiceCommunication);

        if (inBuilder.openStream(inputStream) != oboe::Result::OK) return false;

        sampleRate = static_cast<float>(inputStream->getSampleRate());
        updateFilters();

        oboe::AudioStreamBuilder outBuilder;
        outBuilder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(1)
            ->setSampleRate(inputStream->getSampleRate())
            ->setDataCallback(this);

        if (outBuilder.openStream(outputStream) != oboe::Result::OK) {
            inputStream->close();
            return false;
        }

        inputBuffer.resize(2048, 0.0f);
        delayLine.assign(kDelaySize, 0.0f);

        inputStream->requestStart();
        outputStream->requestStart();
        return true;
    }

    void stop() {
        if (outputStream) { outputStream->stop(); outputStream->close(); outputStream.reset(); }
        if (inputStream) { inputStream->stop(); inputStream->close(); inputStream.reset(); }
    }

    void updateFilters() {
        hpFilter.setHighPass(thinCutoffHz.load(), sampleRate);
        lpFilter.setLowPass(softCutoffHz.load(), sampleRate);
    }

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* /*audioStream*/, void* audioData, int32_t numFrames) override {

        auto* out = static_cast<float*>(audioData);
        if (numFrames > static_cast<int32_t>(inputBuffer.size())) {
            inputBuffer.resize(numFrames);
        }

        auto result = inputStream->read(inputBuffer.data(), numFrames, 0);
        int32_t framesRead = result ? result.value() : 0;

        if (framesRead < numFrames) {
            std::fill(inputBuffer.begin() + framesRead, inputBuffer.begin() + numFrames, 0.0f);
        }

        if (bypassed.load()) {
            std::copy(inputBuffer.begin(), inputBuffer.begin() + numFrames, out);
            return oboe::DataCallbackResult::Continue;
        }

        const float ratio = pitchRatio.load();
        const float gain = outputGain.load();
        const float phasorInc = (1.0f - ratio) / kWindowSamples;

        for (int i = 0; i < numFrames; ++i) {
            float x = hpFilter.process(inputBuffer[i]);
            delayLine[writeIdx] = x;

            float p1 = phase;
            float p2 = phase + 0.5f;
            if (p2 >= 1.0f) p2 -= 1.0f;

            float tap1 = readDelay(p1 * kWindowSamples);
            float tap2 = readDelay(p2 * kWindowSamples);

            float w1 = 1.0f - fabsf(2.0f * p1 - 1.0f);
            float w2 = 1.0f - fabsf(2.0f * p2 - 1.0f);
            float pitched = tap1 * w1 + tap2 * w2;

            phase += phasorInc;
            if (phase >= 1.0f) phase -= 1.0f;
            if (phase < 0.0f) phase += 1.0f;

            writeIdx = (writeIdx + 1) & kDelayMask;

            float soft = lpFilter.process(pitched) * gain;
            out[i] = tanhf(soft);
        }

        return oboe::DataCallbackResult::Continue;
    }

private:
    static constexpr int kDelaySize = 4096;
    static constexpr int kDelayMask = kDelaySize - 1;
    static constexpr float kWindowSamples = 1400.0f;

    std::shared_ptr<oboe::AudioStream> inputStream;
    std::shared_ptr<oboe::AudioStream> outputStream;
    std::vector<float> inputBuffer;
    std::vector<float> delayLine;

    int writeIdx = 0;
    float phase = 0.0f;
    float sampleRate = 48000.0f;

    Biquad hpFilter;
    Biquad lpFilter;

    float readDelay(float delaySamples) const {
        float readPos = static_cast<float>(writeIdx) - delaySamples;
        while (readPos < 0.0f) readPos += kDelaySize;
        int idx0 = static_cast<int>(readPos) & kDelayMask;
        int idx1 = (idx0 + 1) & kDelayMask;
        float frac = readPos - floorf(readPos);
        return delayLine[idx0] * (1.0f - frac) + delayLine[idx1] * frac;
    }
};

static RealTimeVoiceEngine gEngine;

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_safevoice_ffchanger_AudioEngine_nativeStart(JNIEnv*, jobject) {
    return gEngine.start();
}

JNIEXPORT void JNICALL
Java_com_safevoice_ffchanger_AudioEngine_nativeStop(JNIEnv*, jobject) {
    gEngine.stop();
}

JNIEXPORT void JNICALL
Java_com_safevoice_ffchanger_AudioEngine_nativeSetVoiceParams(
    JNIEnv*, jobject, jfloat pitchRatio, jfloat thinHz, jfloat softHz, jfloat gain) {
    gEngine.pitchRatio.store(pitchRatio);
    gEngine.thinCutoffHz.store(thinHz);
    gEngine.softCutoffHz.store(softHz);
    gEngine.outputGain.store(gain);
    gEngine.updateFilters();
}

}
