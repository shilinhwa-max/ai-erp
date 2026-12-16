<template>
  <view class="page">
    <view class="header">
      <text class="hello">{{ user ? user.realName || user.username : '未登录' }}</text>
      <text class="role">{{ user ? (user.roles || []).join(' / ') : '' }}</text>
    </view>

    <view class="grid">
      <view class="stat"><text class="num">{{ stats.receivable }}</text><text class="label">应收单</text></view>
      <view class="stat"><text class="num">{{ stats.overdue }}</text><text class="label">超期应收</text></view>
      <view class="stat"><text class="num">{{ stats.payable }}</text><text class="label">应付单</text></view>
      <view class="stat"><text class="num">{{ stats.pendingBind }}</text><text class="label">待审绑定</text></view>
    </view>

    <view class="panel" @click="goAi">
      <view class="panel-title">🤖 AI 经营助手</view>
      <view class="empty" style="text-align:left;padding:8rpx 0">语音/文字提问，出报表、查超期、要补货建议 ›</view>
    </view>

    <view v-if="isAdmin" class="panel">
      <view class="panel-title">小程序绑定审批</view>
      <view v-if="binds.length === 0" class="empty">暂无待审批申请</view>
      <view v-for="b in binds" :key="b.id" class="row">
        <view class="row-main">
          <text class="openid">{{ b.openid }}</text>
          <text class="meta">{{ b.nickname || '未填昵称' }} · {{ format(b.createTime) }}</text>
        </view>
        <view class="actions">
          <button size="mini" class="btn ok" @click="approve(b.id, true)">通过</button>
          <button size="mini" class="btn no" @click="approve(b.id, false)">拒绝</button>
        </view>
      </view>
    </view>

    <view class="panel">
      <view class="panel-title">超期应收</view>
      <view v-if="overdue.length === 0" class="empty">暂无超期应收</view>
      <view v-for="a in overdue" :key="a.id" class="row">
        <view class="row-main">
          <text class="openid">{{ a.docNo }}</text>
          <text class="meta">到期 {{ a.dueDate }}</text>
        </view>
        <text class="amount">¥{{ a.amount }}</text>
      </view>
    </view>

    <button class="btn logout" @click="logout">退出登录</button>
  </view>
</template>

<script setup>
import { reactive, ref, computed } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { get, post, getUser, getToken, clearSession } from '../../utils/request.js'

const user = ref(null)
const isAdmin = computed(() => user.value && (user.value.roles || []).includes('ADMIN'))
const stats = reactive({ receivable: 0, overdue: 0, payable: 0, pendingBind: 0 })
const overdue = ref([])
const binds = ref([])

function format(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : ''
}

onShow(async () => {
  user.value = getUser()
  if (!getToken() || !user.value) {
    uni.switchTab({ url: '/pages/login/login' })
    return
  }
  await load()
})

async function load() {
  try {
    const [ar, ovd, ap] = await Promise.all([
      get('/api/finance/receivable?page=1&size=1'),
      get('/api/finance/receivable/overdue'),
      get('/api/finance/payable?page=1&size=1')
    ])
    if (ar.code === 200) stats.receivable = ar.data.total
    if (ovd.code === 200) { overdue.value = ovd.data || []; stats.overdue = overdue.value.length }
    if (ap.code === 200) stats.payable = ap.data.total
  } catch (e) { /* ignore */ }
  if (isAdmin.value) {
    try {
      const r = await get('/api/wx/bind/requests?status=0')
      if (r.code === 200) { binds.value = r.data || []; stats.pendingBind = binds.value.length }
    } catch (e) { /* ignore */ }
  }
}

async function approve(id, pass) {
  const r = await post('/api/wx/bind/approve', { id, pass })
  if (r.code === 200) {
    uni.showToast({ title: pass ? '已通过' : '已拒绝', icon: 'success' })
    await load()
  } else {
    uni.showToast({ title: r.message || '操作失败', icon: 'none' })
  }
}

function goAi() {
  uni.navigateTo({ url: '/pages/ai/ai' })
}

function logout() {
  clearSession()
  uni.switchTab({ url: '/pages/login/login' })
}
</script>

<style scoped>
.page { padding: 24rpx; }
.header { padding: 20rpx 8rpx 30rpx; }
.hello { font-size: 40rpx; font-weight: 700; display: block; }
.role { color: #6b7280; font-size: 24rpx; }
.grid { display: flex; gap: 16rpx; margin-bottom: 24rpx; }
.stat { flex: 1; background: #fff; border-radius: 16rpx; padding: 24rpx 12rpx; text-align: center; }
.num { display: block; font-size: 44rpx; font-weight: 700; color: #2563eb; }
.label { font-size: 22rpx; color: #6b7280; }
.panel { background: #fff; border-radius: 16rpx; padding: 24rpx; margin-bottom: 24rpx; }
.panel-title { font-weight: 600; margin-bottom: 16rpx; }
.empty { color: #9ca3af; text-align: center; padding: 20rpx 0; font-size: 24rpx; }
.row { display: flex; justify-content: space-between; align-items: center; padding: 16rpx 0; border-bottom: 1rpx solid #f3f4f6; }
.openid { display: block; font-size: 26rpx; }
.meta { color: #9ca3af; font-size: 22rpx; }
.amount { color: #dc2626; font-weight: 600; }
.actions { display: flex; gap: 12rpx; }
.btn.ok { background: #059669; color: #fff; }
.btn.no { background: #e5e7eb; color: #374151; }
.btn.logout { margin-top: 20rpx; background: #fff; color: #dc2626; border-radius: 12rpx; }
</style>
