<template>
  <section class="login-brand">
    <div class="auth-brand-name">
      <img :src="logo" alt="" />
      <div>校园体育<span>CAMPUS SPORTS</span></div>
    </div>
    <div class="brand-message">
      <span class="brand-eyebrow">每一份热爱，都值得上场</span>
      <h2>奔赴热爱<br />超越每一个自己<span>。</span></h2>
      <p>从报名到赛场，从拼搏到荣耀。<br />让校园体育的每一刻，井然有序。</p>
    </div>
    <AthleticsTrack class="auth-track" />
    <div class="brand-bottom"><span>赛事 · 赛程 · 成绩</span><span>一起，让热爱发生 ↗</span></div>
  </section>
</template>

<script setup lang="ts">
import logo from '@/assets/logo.svg'
import AthleticsTrack from '@/components/AthleticsTrack.vue'
</script>

<style lang="scss" scoped>
.login-brand { position: relative; overflow: hidden; display: flex; flex-direction: column; padding: 42px; background: #182a35; color: #eef4f7; }
.auth-brand-name { position: relative; z-index: 1; display: flex; align-items: center; gap: 12px; font-size: 20px; font-weight: 600; letter-spacing: 2px; }
.auth-brand-name img { width: 39px; height: 39px; }
.auth-brand-name span { display: block; font-size: 10px; letter-spacing: 3px; color: #8fa3af; margin-top: 5px; font-weight: 400; }
.brand-message { position: relative; z-index: 1; margin-top: 68px; }
.brand-eyebrow { color: #b8cbd4; font-size: 12px; letter-spacing: 3px; }
.brand-message h2 { margin: 20px 0; font-size: clamp(30px, 3vw, 42px); font-weight: 600; line-height: 1.5; letter-spacing: 2px; }
.brand-message h2 span { color: #e0b56a; }
.brand-message p { color: #c2d2d8; font-size: 13px; line-height: 2; margin: 0; }
.auth-track { position: absolute; width: 400px; right: -80px; bottom: -18px; color: #9bbbc5; opacity: .62; }
.brand-bottom { z-index: 1; margin-top: auto; padding-top: 100px; display: flex; flex-wrap: wrap; justify-content: space-between; gap: 12px; font-size: 12px; color: #94aab5; letter-spacing: 1px; }
@media (max-width: 960px) { .login-brand { padding: 34px; } }
@media (max-width: 680px) {
  .login-brand { padding: 24px; min-height: 150px; }
  .auth-brand-name { font-size: 17px; }
  .auth-brand-name img { width: 34px; height: 34px; }
  .brand-message { margin-top: 22px; }
  .brand-message h2, .brand-message p, .brand-bottom { display: none; }
  .brand-eyebrow { font-size: 12px; letter-spacing: 2px; }
  .auth-track { width: 240px; bottom: -55px; right: -45px; opacity: .5; }
}
</style>
