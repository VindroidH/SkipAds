import { Rule, RULE_DEFAULTS } from './ruleModels';
import { RuleSettings } from './ruleSettings';

export interface AccessibilityNode {
  id: string;
  text: string;
  clickable: boolean;
  bounds: {
    left: number;
    top: number;
    right: number;
    bottom: number;
  };
}

export interface AccessibilityEventInput {
  packageName: string;
  className: string;
  windowId: number;
  eventType: string;
  nodes: AccessibilityNode[];
}

export interface ServiceLogEntry {
  id: string;
  timestamp: string;
  level: 'debug' | 'info' | 'warn' | 'action';
  message: string;
}

export interface ActionOutcome {
  matched: boolean;
  action?: 'click' | 'gesture_tap' | 'back';
  keyword?: string;
  nodeId?: string;
  nodeText?: string;
  tapPoint?: { x: number; y: number };
  attempt: number;
}

export class SkipAdsServiceEngine {
  public static readonly DELAY_MILLIS = 200;
  public static readonly MAX_TRY_TIMES = 15; // 200ms * 15 = 3s

  private triggeredApps = new Map<string, number>();
  private appSkipAdsTimes = new Map<string, number>();
  private activeTimers = new Set<number>();

  public resetWindowCache(): void {
    this.triggeredApps.clear();
    this.appSkipAdsTimes.clear();
    this.clearTimers();
  }

  public clearTimers(): void {
    for (const timerId of this.activeTimers) {
      window.clearTimeout(timerId);
    }
    this.activeTimers.clear();
  }

  public onAccessibilityEvent(
    event: AccessibilityEventInput,
    settings: RuleSettings,
    serviceEnabled: boolean,
    onLog: (entry: ServiceLogEntry) => void,
    onOutcome: (outcome: ActionOutcome) => void,
    getLatestNodes: () => AccessibilityNode[]
  ): void {
    if (!serviceEnabled) {
      onLog(this.createLog('warn', 'Accessibility service is not authorized. Event ignored.'));
      return;
    }

    if (!event.packageName.trim() || !event.className.trim()) {
      return;
    }

    const packageName = event.packageName.trim().toLowerCase();
    const className = event.className.trim().toLowerCase();
    const key = `${packageName}/${className}`;

    onLog(
      this.createLog(
        'debug',
        `[onAccessibilityEvent] app: ${key}, event: ${event.eventType}, windowId: ${event.windowId}`
      )
    );

    const prevWindowId = this.triggeredApps.get(key) ?? -1;
    if (prevWindowId === event.windowId) {
      onLog(this.createLog('debug', '[onAccessibilityEvent] same window id, ignore'));
      return;
    }

    const rule = settings.getRule(packageName);
    if (!rule) {
      onLog(this.createLog('debug', '[onAccessibilityEvent] not found rule'));
      return;
    }

    const ruleClasses = rule.classes;
    if (
      ruleClasses.length > 0 &&
      !ruleClasses.includes(RULE_DEFAULTS.DEFAULT_CLASS) &&
      !ruleClasses.includes(className)
    ) {
      onLog(this.createLog('debug', '[onAccessibilityEvent] no matching class, ignore'));
      return;
    }

    onLog(this.createLog('info', `[onAccessibilityEvent] rule: ${rule.toString()}`));
    this.triggeredApps.set(key, event.windowId);

    const initialOutcome = this.skipAds(event.nodes, packageName, className, rule, 1, onLog);
    if (initialOutcome.matched) {
      this.appSkipAdsTimes.delete(packageName);
      onOutcome(initialOutcome);
    } else {
      this.appSkipAdsTimes.set(packageName, 1);
      onLog(
        this.createLog(
          'debug',
          `[skipAdsLater] no target found yet, scheduling retry every ${SkipAdsServiceEngine.DELAY_MILLIS}ms (max ${SkipAdsServiceEngine.MAX_TRY_TIMES})`
        )
      );
      this.skipAdsLater(packageName, className, rule, onLog, onOutcome, getLatestNodes);
    }
  }

  private skipAdsLater(
    packageName: string,
    className: string,
    rule: Rule,
    onLog: (entry: ServiceLogEntry) => void,
    onOutcome: (outcome: ActionOutcome) => void,
    getLatestNodes: () => AccessibilityNode[]
  ): void {
    const timerId = window.setTimeout(() => {
      this.activeTimers.delete(timerId);
      const currentTimes = this.appSkipAdsTimes.get(packageName) ?? 1;
      const attempt = currentTimes + 1;
      const nodes = getLatestNodes();

      const outcome = this.skipAds(nodes, packageName, className, rule, attempt, onLog);
      if (outcome.matched) {
        this.appSkipAdsTimes.delete(packageName);
        onOutcome(outcome);
        return;
      }

      this.appSkipAdsTimes.set(packageName, attempt);
      if (attempt < SkipAdsServiceEngine.MAX_TRY_TIMES) {
        this.skipAdsLater(packageName, className, rule, onLog, onOutcome, getLatestNodes);
      } else {
        this.appSkipAdsTimes.delete(packageName);
        onLog(
          this.createLog(
            'warn',
            `[skipAdsLater] reached MAX_TRY_TIMES (${SkipAdsServiceEngine.MAX_TRY_TIMES}) for ${packageName}, stopping`
          )
        );
        onOutcome({ matched: false, attempt });
      }
    }, SkipAdsServiceEngine.DELAY_MILLIS);

    this.activeTimers.add(timerId);
  }

  private skipAds(
    nodes: AccessibilityNode[],
    packageName: string,
    className: string,
    rule: Rule,
    attempt: number,
    onLog: (entry: ServiceLogEntry) => void
  ): ActionOutcome {
    if (rule.type === RULE_DEFAULTS.TYPE_DEFAULT) {
      return this.performAction(
        nodes,
        packageName,
        RULE_DEFAULTS.DEFAULT_KEYWORD,
        RULE_DEFAULTS.ACTION_CLICK,
        attempt,
        onLog
      );
    }

    if (rule.type === RULE_DEFAULTS.TYPE_CUSTOM) {
      let lastOutcome: ActionOutcome = { matched: false, attempt };
      for (const customRule of rule.customRules.values()) {
        const { keyword, className: clzName, action } = customRule;
        if (!clzName || className.toLowerCase() === clzName.toLowerCase()) {
          lastOutcome = this.performAction(nodes, packageName, keyword, action, attempt, onLog);
        }
      }
      return lastOutcome;
    }

    onLog(this.createLog('warn', `[skipAds] unknown rule type: ${rule.type}`));
    return { matched: true, attempt };
  }

  private performAction(
    nodes: AccessibilityNode[],
    packageName: string,
    keyword: string,
    action: string,
    attempt: number,
    onLog: (entry: ServiceLogEntry) => void
  ): ActionOutcome {
    if (!keyword) {
      return { matched: false, attempt };
    }

    for (const info of nodes) {
      if (!info.text || !info.text.toLowerCase().includes(keyword.toLowerCase())) {
        continue;
      }

      onLog(this.createLog('action', `[performAction] ${packageName}, action: ${action}, keyword: "${keyword}"`));

      if (action === RULE_DEFAULTS.ACTION_CLICK) {
        if (info.clickable) {
          return {
            matched: true,
            action: 'click',
            keyword,
            nodeId: info.id,
            nodeText: info.text,
            attempt,
          };
        }
        const x = (info.bounds.left + info.bounds.right) / 2;
        const y = (info.bounds.top + info.bounds.bottom) / 2;
        onLog(
          this.createLog(
            'action',
            `[performAction] node not clickable, dispatching gesture tap at (${x.toFixed(1)}, ${y.toFixed(1)})`
          )
        );
        return {
          matched: true,
          action: 'gesture_tap',
          keyword,
          nodeId: info.id,
          nodeText: info.text,
          tapPoint: { x, y },
          attempt,
        };
      }

      if (action === RULE_DEFAULTS.ACTION_BACK) {
        onLog(this.createLog('action', '[performAction] executing GLOBAL_ACTION_BACK'));
        return {
          matched: true,
          action: 'back',
          keyword,
          nodeId: info.id,
          nodeText: info.text,
          attempt,
        };
      }

      onLog(this.createLog('warn', `[performAction] unknown action: ${action}`));
      return { matched: true, attempt };
    }

    return { matched: false, attempt };
  }

  private createLog(level: ServiceLogEntry['level'], message: string): ServiceLogEntry {
    const now = new Date();
    const timestamp = now.toTimeString().slice(0, 8) + '.' + String(now.getMilliseconds()).padStart(3, '0');
    return {
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      timestamp,
      level,
      message,
    };
  }
}
