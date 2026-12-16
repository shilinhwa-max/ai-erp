<template>
  <view class="page">
    <scroll-view class="msgs" scroll-y :scroll-into-view="scrollTo">
      <view v-if="!messages.length" class="placeholder">
        <text class="ph-title">AI 经营助手</text>
        <text class="ph-sub">支持语音输入，例如「哪些客户超期了」「补货建议」「今天卖了多少」</text>
      </view>
      <view v-for="(m, i) in messages" :key="i" :id="'msg' + i" class="msg" :class="m.role">
        <view class="bubble" :class="m.role">
          <text v-if="m.loading">思考中…</text>
          <text v-else>{{ m.content }}</text>
        </view>
        <view v-if="m.evidence" class="evidence">依据：{{ m.evidence }}</view>
        <view v-if="m.role === 'assistant' && !m.loading" class="ops">
          <text class="op" @click="playTts(m.content)">🔊 播报</text>
        </view>
      </view>
    </scroll-view>

    <view class="scenarios">
      <scroll-view scroll-x class="scenario-scroll">
        <text v-for="s in scenarios" :key="s.code" class="chip"
              :class="{ active: s.code === scenario }" @click="scenario = s.code">{{ s.name }}</text>
      </scroll-view>
    </view>

    <view class="toolbar">
      <input class="input" v-model="draft" placeholder="输入问题…" :confirm-type="'send'" @confirm="sendText" />
      <button class="btn voice" :class="{ recording }" @touchstart.prevent="startVoice" @touchend.prevent="stopVoice">
        {{ recording ? '松开结束' : '🎤 语音' }}
      </button>
      <button class="btn send" :disabled="sending" @click="sendText">发送</button>
    </view>
    <view class="summary-row">
      <text class="op" @click="playDailySummary">📢 播报今日经营日报</text>
    </view>
  </view>
</template>

<script setup>
import { ref, nextTick } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import { get, post, getToken } from '../../utils/request.js'

const scenarios = ref([])
const scenario = ref('')
const messages = ref([])
const draft = ref('')
const recording = ref(false)
const sending = ref(false)
const scrollTo = ref('')
const conversationId = ref(null)

let recorder = null
let audio = null
let plugin = null

onLoad(() => {
  try { plugin = requirePlugin('WechatSI') } catch (e) { plugin = null }
  audio = uni.createInnerAudioContext()
  audio.onEnded(() => {})
  recorder = uni.getRecorderManager()
  recorder.onStop((res) => onRecordStop(res))
  loadScenarios()
})

onUnload(() => {
  audio && audio.stop()
  audio && audio.destroy()
})

async function loadScenarios() {
  const r = await get('/api/ai/scenarios')
  if (r.code === 200) {
    scenarios.value = r.data || []
    if (scenarios.value.length) scenario.value = scenarios.value[0].code
  }
}

function scrollBottom() {
  nextTick(() => { scrollTo.value = 'msg' + (messages.value.length - 1) })
}

async function sendText() {
  if (sending.value) return
  const text = draft.value.trim()
  if (!text) return
  if (!scenario.value) {
    uni.showToast({ title: '场景加载中', icon: 'none' })
    return
  }
  sending.value = true
  draft.value = ''
  messages.value.push({ role: 'user', content: text })
  const reply = { role: 'assistant', content: '', loading: true }
  messages.value.push(reply)
  scrollBottom()
  try {
    const body = { scenario: scenario.value, message: text }
    if (conversationId.value) body.conversationId = conversationId.value
    const r = await post('/api/ai/chat', body)
    reply.loading = false
    if (r.code === 200 && r.data) {
      conversationId.value = r.data.conversationId || conversationId.value
      reply.content = r.data.answer || '(无回答)'
      reply.evidence = r.data.evidence || ''
      playTts(reply.content)
    } else {
      reply.content = r.message || '请求失败'
    }
  } catch (e) {
    reply.loading = false
    reply.content = e.message || '网络错误'
  } finally {
    sending.value = false
  }
  scrollBottom()
}

// ============ 语音输入 ============

function startVoice() {
  if (!plugin) {
    uni.showToast({ title: '语音功能需在微信端使用', icon: 'none' })
    return
  }
  recording.value = true
  recorder.start({ duration: 60000, sampleRate: 16000, numberOfChannels: 1, encodeBitRate: 48000, format: 'mp3' })
}

function stopVoice() {
  if (!recording.value) return
  recording.value = false
  recorder.stop()
}

function onRecordStop(res) {
  if (!res || !res.tempFilePath) return
  uni.showLoading({ title: '识别中…' })
  plugin.voiceToText({
    filePath: res.tempFilePath,
    lang: 'zh_CN',
    success(r) {
      uni.hideLoading()
      const text = (r.result || '').trim()
      if (!text) {
        uni.showToast({ title: '未识别到内容', icon: 'none' })
        return
      }
      draft.value = text
      sendText()
    },
    fail() {
      uni.hideLoading()
      uni.showToast({ title: '语音识别失败', icon: 'none' })
    }
  })
}

// ============ TTS 播报 ============

function playTts(text) {
  if (!plugin) {
    uni.showToast({ title: '语音播报需在微信端使用', icon: 'none' })
    return
  }
  const content = (text || '').slice(0, 300)
  if (!content) return
  plugin.textToSpeech({
    lang: 'zh_CN',
    tts: true,
    content,
    success(r) {
      if (r.filename) { audio.src = r.filename; audio.play() }
    },
    fail() {
      uni.showToast({ title: '播报失败', icon: 'none' })
    }
  })
}

async function playDailySummary() {
  try {
    const r = await get('/api/ai/voice-summary')
    if (r.code === 200 && r.data) playTts(r.data)
    else uni.showToast({ title: r.message || '获取日报失败', icon: 'none' })
  } catch (e) {
    uni.showToast({ title: e.message || '网络错误', icon: 'none' })
  }
}
</script>

<style scoped>
.page { display: flex; flex-direction: column; height: 100vh; }
.msgs { flex: 1; padding: 20rpx; }
.placeholder { text-align: center; padding-top: 160rpx; }
.ph-title { display: block; font-size: 40rpx; font-weight: 700; }
.ph-sub { color: #9ca3af; font-size: 24rpx; margin-top: 16rpx; display: block; }
.msg { margin-bottom: 24rpx; }
.msg.user { text-align: right; }
.msg.assistant { text-align: left; }
.bubble {
  display: inline-block; max-width: 80%; padding: 18rpx 24rpx;
  border-radius: 16rpx; font-size: 28rpx; line-height: 1.5; text-align: left;
}
.bubble.user { background: #2563eb; color: #fff; border-bottom-right-radius: 4rpx; }
.bubble.assistant { background: #fff; color: #111827; border-bottom-left-radius: 4rpx; }
.evidence { font-size: 20rpx; color: #9ca3af; margin-top: 6rpx; }
.ops { margin-top: 6rpx; }
.op { color: #2563eb; font-size: 24rpx; }
.scenarios { background: #fff; padding: 10rpx 16rpx; border-top: 1rpx solid #f3f4f6; }
.scenario-scroll { white-space: nowrap; }
.chip {
  display: inline-block; padding: 8rpx 22rpx; margin-right: 12rpx; border-radius: 28rpx;
  background: #f3f4f6; color: #374151; font-size: 24rpx;
}
.chip.active { background: #dbeafe; color: #2563eb; font-weight: 600; }
.toolbar { display: flex; align-items: center; gap: 12rpx; padding: 14rpx 16rpx; background: #fff; }
.input {
  flex: 1; border: 1rpx solid #e5e7eb; border-radius: 12rpx; padding: 14rpx 18rpx; font-size: 28rpx;
}
.btn { border-radius: 12rpx; font-size: 26rpx; padding: 0 20rpx; line-height: 2.4; }
.btn.voice { background: #f3f4f6; color: #374151; }
.btn.voice.recording { background: #dc2626; color: #fff; }
.btn.send { background: #2563eb; color: #fff; }
.summary-row { text-align: center; padding: 10rpx 0 16rpx; background: #fff; }
</style>
