import { md5Hex } from './md5';

export interface CustomRuleJson {
  keyword?: string;
  class?: string;
  action?: string;
}

export interface RuleJson {
  package: string;
  rule?: string;
  custom_rules?: CustomRuleJson[];
}

export const RULE_DEFAULTS = {
  TYPE_DEFAULT: 'default',
  TYPE_CUSTOM: 'custom',
  ACTION_CLICK: 'click',
  ACTION_BACK: 'back',
  DEFAULT_KEYWORD: '跳过',
  DEFAULT_CLASS: '',
  DEFAULT_ACTION: 'click',
} as const;

export class CustomRule {
  public readonly keyword: string;
  public readonly className: string;
  public readonly action: string;
  public readonly id: string;

  constructor(keyword?: string, className?: string, action?: string) {
    this.keyword = keyword && keyword.length > 0 ? keyword : RULE_DEFAULTS.DEFAULT_KEYWORD;
    this.className = className && className.length > 0 ? className : RULE_DEFAULTS.DEFAULT_CLASS;
    this.action = action && action.length > 0 ? action : RULE_DEFAULTS.DEFAULT_ACTION;
    this.id = md5Hex(`${this.keyword}|${this.className}|${this.action}`);
  }
}

export class Rule {
  public readonly packageName: string;
  public readonly type: string;
  public readonly customRules: Map<string, CustomRule>;
  public readonly classes: string[];

  constructor(json: RuleJson) {
    this.packageName = (json.package ?? '').trim();
    this.type = (json.rule && json.rule.length > 0 ? json.rule : RULE_DEFAULTS.TYPE_DEFAULT).toLowerCase();
    this.customRules = new Map<string, CustomRule>();
    this.classes = [];

    if (this.type === RULE_DEFAULTS.TYPE_CUSTOM && Array.isArray(json.custom_rules)) {
      for (const item of json.custom_rules) {
        if (!item || typeof item !== 'object') continue;
        const key = (
          typeof item.keyword === 'string' && item.keyword.length > 0
            ? item.keyword
            : RULE_DEFAULTS.DEFAULT_KEYWORD
        ).toLowerCase();
        const cls = (
          typeof item.class === 'string' && item.class.length > 0
            ? item.class
            : RULE_DEFAULTS.DEFAULT_CLASS
        ).toLowerCase();
        const action = (
          typeof item.action === 'string' && item.action.length > 0
            ? item.action
            : RULE_DEFAULTS.ACTION_CLICK
        ).toLowerCase();

        const customRule = new CustomRule(key, cls, action);
        this.customRules.set(customRule.id, customRule);
        if (!this.classes.includes(cls)) {
          this.classes.push(cls);
        }
      }
    }
  }

  public toString(): string {
    let out = `type: ${this.type}`;
    if (this.type === RULE_DEFAULTS.TYPE_DEFAULT) {
      out += `, keyword: ${RULE_DEFAULTS.DEFAULT_KEYWORD}`;
    }
    if (this.customRules.size > 0) {
      out += ', custom rule:';
      for (const cr of this.customRules.values()) {
        out += ` [keyword: ${cr.keyword}, className: ${cr.className}, action: ${cr.action}]`;
      }
    }
    return out;
  }
}
