import { RuleJson } from './ruleModels';
import { AccessibilityNode } from './skipAdsService';

export const BUNDLED_APP_RULES: RuleJson[] = [
  {
    package: 'com.netease.cloudmusic',
    rule: 'custom',
    custom_rules: [
      { class: 'com.netease.cloudmusic.activity.MainActivity' },
      { class: 'com.netease.cloudmusic.activity.LoadingAdActivity' },
    ],
  },
  {
    package: 'com.smzdm.client.android',
    rule: 'custom',
    custom_rules: [
      { class: 'com.smzdm.client.android.app.WelComeActivity' },
      { keyword: '马上更新', class: 'android.app.Dialog', action: 'back' },
      { keyword: '广告', class: 'android.app.Dialog', action: 'back' },
    ],
  },
  {
    package: 'com.sankuai.meituan.takeoutnew',
    rule: 'custom',
    custom_rules: [
      { class: 'com.sankuai.meituan.takeoutnew.ui.page.boot.SplashAdActivity' },
      {
        keyword: '发现新版本',
        class: 'com.sankuai.waimai.business.page.homepage.widget.dialog.UpdateForceInstallDialog',
        action: 'back',
      },
    ],
  },
  {
    package: 'tv.danmaku.bili',
    rule: 'custom',
    custom_rules: [{ class: 'tv.danmaku.bili.MainActivityV2' }],
  },
  {
    package: 'com.jingdong.app.mall',
    rule: 'custom',
    custom_rules: [{ class: 'com.jingdong.app.mall.MainFrameActivity' }],
  },
];

export interface SimulationScenario {
  id: string;
  label: string;
  packageName: string;
  className: string;
  windowId: number;
  eventType: string;
  delayedAppearanceMs: number;
  screenTitle: string;
  screenSubtitle: string;
  nodes: AccessibilityNode[];
}

export const SAMPLE_SCENARIOS: SimulationScenario[] = [
  {
    id: 'netease-splash',
    label: 'NetEase CloudMusic Splash Ad',
    packageName: 'com.netease.cloudmusic',
    className: 'com.netease.cloudmusic.activity.LoadingAdActivity',
    windowId: 101,
    eventType: 'TYPE_WINDOW_STATE_CHANGED',
    delayedAppearanceMs: 0,
    screenTitle: 'NetEase CloudMusic',
    screenSubtitle: 'Brand launch promotion (5s)',
    nodes: [
      {
        id: 'tv_ad_banner',
        text: 'Brand Campaign Banner',
        clickable: false,
        bounds: { left: 24, top: 120, right: 336, bottom: 480 },
      },
      {
        id: 'btn_skip_ad',
        text: '跳过 4s',
        clickable: true,
        bounds: { left: 256, top: 36, right: 340, bottom: 72 },
      },
    ],
  },
  {
    id: 'smzdm-update-dialog',
    label: 'SMZDM Force Update Dialog',
    packageName: 'com.smzdm.client.android',
    className: 'android.app.Dialog',
    windowId: 204,
    eventType: 'TYPE_WINDOW_STATE_CHANGED',
    delayedAppearanceMs: 0,
    screenTitle: '什么值得买',
    screenSubtitle: 'Version 10.8.2 update prompt',
    nodes: [
      {
        id: 'dialog_title',
        text: '发现新版客户端，立即体验全新界面',
        clickable: false,
        bounds: { left: 48, top: 200, right: 312, bottom: 260 },
      },
      {
        id: 'btn_update_now',
        text: '马上更新',
        clickable: true,
        bounds: { left: 72, top: 320, right: 288, bottom: 368 },
      },
    ],
  },
  {
    id: 'meituan-delayed-splash',
    label: 'Meituan Delayed Splash (Retry Loop)',
    packageName: 'com.sankuai.meituan.takeoutnew',
    className: 'com.sankuai.meituan.takeoutnew.ui.page.boot.SplashAdActivity',
    windowId: 309,
    eventType: 'TYPE_WINDOW_STATE_CHANGED',
    delayedAppearanceMs: 800,
    screenTitle: '美团外卖',
    screenSubtitle: 'Skip button renders after 800ms',
    nodes: [
      {
        id: 'ad_container',
        text: 'Weekend Meal Voucher',
        clickable: false,
        bounds: { left: 24, top: 140, right: 336, bottom: 460 },
      },
      {
        id: 'skip_label',
        text: '跳过广告',
        clickable: false,
        bounds: { left: 248, top: 38, right: 340, bottom: 70 },
      },
    ],
  },
  {
    id: 'bili-splash',
    label: 'Bilibili Splash Ad',
    packageName: 'tv.danmaku.bili',
    className: 'tv.danmaku.bili.MainActivityV2',
    windowId: 412,
    eventType: 'TYPE_WINDOW_STATE_CHANGED',
    delayedAppearanceMs: 0,
    screenTitle: '哔哩哔哩',
    screenSubtitle: 'Launch screen ad',
    nodes: [
      {
        id: 'bili_skip',
        text: '跳过 3',
        clickable: true,
        bounds: { left: 256, top: 36, right: 340, bottom: 72 },
      },
    ],
  },
];
