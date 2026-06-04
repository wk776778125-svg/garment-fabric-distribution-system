<script>
export default {
  onLaunch: function () {},
  onShow: function () {},
  onHide: function () {},
}
</script>

<style>
:root {
  --app-bg: #f6f7f9;
  --app-surface: #ffffff;
  --app-surface-soft: #f7f8fa;
  --app-primary: #2563eb;
  --app-primary-strong: #1d4ed8;
  --app-primary-soft: #eaf1ff;
  --app-text: #20242a;
  --app-text-2: #667085;
  --app-text-3: #98a2b3;
  --app-border: #e6e9ef;
  --app-success: #2f9e44;
  --app-warning: #d97706;
  --app-danger: #dc2626;
  --app-radius-lg: 14rpx;
  --app-radius-md: 12rpx;
  --app-shadow: 0 8rpx 22rpx rgba(24, 39, 75, 0.04);
}

page {
  /* 微信小程序端对 :root 里的 CSS 变量兼容不如 H5，把变量也挂到 page 上。 */
  --app-bg: #f6f7f9;
  --app-surface: #ffffff;
  --app-surface-soft: #f7f8fa;
  --app-primary: #2563eb;
  --app-primary-strong: #1d4ed8;
  --app-primary-soft: #eaf1ff;
  --app-text: #20242a;
  --app-text-2: #667085;
  --app-text-3: #98a2b3;
  --app-border: #e6e9ef;
  --app-success: #2f9e44;
  --app-warning: #d97706;
  --app-danger: #dc2626;
  --app-radius-lg: 14rpx;
  --app-radius-md: 12rpx;
  --app-shadow: 0 8rpx 22rpx rgba(24, 39, 75, 0.04);
  background: #f6f7f9;
  background: var(--app-bg);
  color: #20242a;
  color: var(--app-text);
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
}

view,
text,
button,
input,
picker {
  box-sizing: border-box;
}

button::after {
  border: none;
}

.app-page {
  min-height: 100vh;
  padding: 28rpx;
  background: #f6f7f9;
  background: var(--app-bg);
}

.app-shell {
  display: flex;
  flex-direction: column;
  gap: 20rpx;
}

.app-hero {
  padding: 10rpx 4rpx 4rpx;
}

.app-title {
  display: block;
  font-size: 38rpx;
  line-height: 1.22;
  font-weight: 700;
  color: #20242a;
  color: var(--app-text);
}

.app-subtitle {
  display: block;
  margin-top: 10rpx;
  font-size: 25rpx;
  line-height: 1.55;
  color: #667085;
  color: var(--app-text-2);
}

.app-panel {
  background: #ffffff;
  background: var(--app-surface);
  border: 1rpx solid #e6e9ef;
  border: 1rpx solid var(--app-border);
  border-radius: 14rpx;
  border-radius: var(--app-radius-lg);
  box-shadow: 0 8rpx 22rpx rgba(24, 39, 75, 0.04);
  box-shadow: var(--app-shadow);
}

.app-panel-soft {
  background: #ffffff;
  background: var(--app-surface);
}

.app-card {
  background: #ffffff;
  background: var(--app-surface);
  border: 1rpx solid #e6e9ef;
  border: 1rpx solid var(--app-border);
  border-radius: 14rpx;
  border-radius: var(--app-radius-lg);
  box-shadow: 0 8rpx 22rpx rgba(24, 39, 75, 0.04);
  box-shadow: var(--app-shadow);
}

.app-section-title {
  display: block;
  font-size: 29rpx;
  line-height: 1.35;
  font-weight: 600;
  color: #20242a;
  color: var(--app-text);
}

.app-section-desc {
  display: block;
  margin-top: 6rpx;
  font-size: 23rpx;
  line-height: 1.5;
  color: #98a2b3;
  color: var(--app-text-3);
}

.app-input {
  width: 100%;
  height: 80rpx;
  padding: 0 22rpx;
  border-radius: 12rpx;
  border-radius: var(--app-radius-md);
  border: 1rpx solid transparent;
  background: #f7f8fa;
  background: var(--app-surface-soft);
  color: #20242a;
  color: var(--app-text);
  font-size: 27rpx;
}

.app-input:focus {
  border-color: rgba(37, 99, 235, 0.26);
  background: #ffffff;
}

.app-btn-primary,
.app-btn-secondary {
  width: 100%;
  height: 80rpx;
  line-height: 80rpx;
  border-radius: 12rpx;
  border-radius: var(--app-radius-md);
  font-size: 28rpx;
  font-weight: 600;
}

.app-btn-primary {
  background: #2563eb;
  background: var(--app-primary);
  color: #ffffff;
  box-shadow: 0 8rpx 18rpx rgba(37, 99, 235, 0.14);
}

.app-btn-primary[disabled] {
  opacity: 0.62;
}

.app-btn-secondary {
  background: #eaf1ff;
  background: var(--app-primary-soft);
  color: #2563eb;
  color: var(--app-primary);
}

.app-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 40rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  font-size: 22rpx;
  font-weight: 600;
  color: #2563eb;
  color: var(--app-primary);
  background: #eaf1ff;
  background: var(--app-primary-soft);
}

.app-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 44rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  background: #f2f5f9;
  color: #667085;
  color: var(--app-text-2);
  font-size: 23rpx;
}

.app-divider {
  height: 1rpx;
  background: #e6e9ef;
  background: var(--app-border);
}
</style>
