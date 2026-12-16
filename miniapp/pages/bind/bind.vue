<template>
  <view class="page">
    <view class="card">
      <view class="title">绑定 ERP 账号</view>
      <view class="sub">绑定申请需管理员审批通过后才能使用</view>
      <input class="input" v-model="username" placeholder="ERP 用户名" />
      <input class="input" v-model="password" password placeholder="ERP 密码" />
      <button class="btn primary" :loading="loading" @click="doBind">提交绑定申请</button>
      <view v-if="msg" class="tip" :class="ok ? 'ok' : 'err'">{{ msg }}</view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { post } from '../../utils/request.js'

const bindToken = ref('')
const username = ref('')
const password = ref('')
const loading = ref(false)
const msg = ref('')
const ok = ref(false)

onLoad((q) => {
  bindToken.value = q.bindToken ? decodeURIComponent(q.bindToken) : ''
})

async function doBind() {
  if (!username.value || !password.value) {
    msg.value = '请输入用户名和密码'
    ok.value = false
    return
  }
  loading.value = true
  msg.value = ''
  try {
    const r = await post('/api/wx/bind', {
      bindToken: bindToken.value,
      username: username.value,
      password: password.value
    })
    if (r.code === 200) {
      ok.value = true
      msg.value = '已提交，请联系管理员在 PC 端审批'
      setTimeout(() => uni.navigateBack(), 1500)
    } else {
      ok.value = false
      msg.value = r.message || '提交失败'
    }
  } catch (e) {
    ok.value = false
    msg.value = e.message || '网络错误'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.page { display: flex; justify-content: center; padding-top: 160rpx; }
.card { width: 84%; background: #fff; border-radius: 24rpx; padding: 50rpx 40rpx; }
.title { font-size: 40rpx; font-weight: 700; text-align: center; }
.sub { color: #6b7280; font-size: 24rpx; text-align: center; margin: 16rpx 0 40rpx; }
.input { border: 1rpx solid #e5e7eb; border-radius: 12rpx; padding: 20rpx; margin-bottom: 24rpx; }
.btn.primary { background: #2563eb; color: #fff; border-radius: 12rpx; margin-top: 10rpx; }
.tip { margin-top: 30rpx; text-align: center; font-size: 26rpx; }
.tip.ok { color: #059669; }
.tip.err { color: #dc2626; }
</style>
