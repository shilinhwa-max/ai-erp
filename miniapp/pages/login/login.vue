<template>
  <view class="page">
    <view class="card">
      <view class="title">AI-ERP</view>
      <view class="sub">微信一键登录</view>
      <button class="btn primary" :loading="loading" @click="doLogin">微信登录</button>
      <view v-if="status === 'PENDING'" class="tip warn">绑定申请待管理员审批，请稍后重试</view>
      <view v-if="status === 'BOUND_OK'" class="tip ok">登录成功，正在进入…</view>
      <view v-if="errMsg" class="tip err">{{ errMsg }}</view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { post, setSession, getToken, getUser } from '../../utils/request.js'

const loading = ref(false)
const status = ref('')
const errMsg = ref('')

onShow(() => {
  if (getToken() && getUser()) {
    uni.switchTab({ url: '/pages/index/index' })
  }
})

function doLogin() {
  loading.value = true
  errMsg.value = ''
  uni.login({
    provider: 'weixin',
    success: async (wxRes) => {
      try {
        const r = await post('/api/wx/login', { code: wxRes.code })
        if (r.code !== 200) {
          errMsg.value = r.message || '登录失败'
          return
        }
        const d = r.data
        if (d.status === 'BOUND') {
          setSession(d)
          status.value = 'BOUND_OK'
          uni.switchTab({ url: '/pages/index/index' })
        } else if (d.status === 'NEED_BIND') {
          uni.navigateTo({ url: '/pages/bind/bind?bindToken=' + encodeURIComponent(d.bindToken) })
        } else if (d.status === 'PENDING') {
          status.value = 'PENDING'
        }
      } catch (e) {
        errMsg.value = e.message || '网络错误'
      } finally {
        loading.value = false
      }
    },
    fail() {
      loading.value = false
      errMsg.value = '微信登录取消或失败'
    }
  })
}
</script>

<style scoped>
.page { display: flex; justify-content: center; padding-top: 240rpx; }
.card { width: 80%; background: #fff; border-radius: 24rpx; padding: 60rpx 40rpx; text-align: center; }
.title { font-size: 52rpx; font-weight: 700; color: #1f2937; }
.sub { color: #6b7280; margin: 16rpx 0 60rpx; }
.btn.primary { background: #2563eb; color: #fff; border-radius: 12rpx; }
.tip { margin-top: 30rpx; font-size: 26rpx; }
.tip.warn { color: #d97706; }
.tip.ok { color: #059669; }
.tip.err { color: #dc2626; }
</style>
