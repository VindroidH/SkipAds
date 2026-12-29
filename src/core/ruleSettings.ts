import { CONSTANTS } from './constants';
import { Rule, RuleJson } from './ruleModels';

export interface ParseResult {
  ok: boolean;
  rules: Map<string, Rule>;
  rawJson: string;
  entries: RuleJson[];
  error?: string;
}

function getStorageKey(key: string): string {
  return `${CONSTANTS.SP_APP_CONFIG}:${key}`;
}

export function parseRulesJson(jsonText: string): ParseResult {
  try {
    const parsed: unknown = JSON.parse(jsonText);
    if (!Array.isArray(parsed)) {
      return {
        ok: false,
        rules: new Map(),
        rawJson: jsonText,
        entries: [],
        error: 'The rule file has errors, cannot be loaded',
      };
    }

    const rules = new Map<string, Rule>();
    const entries: RuleJson[] = [];

    for (let i = 0; i < parsed.length; i++) {
      const item = parsed[i];
      if (!item || typeof item !== 'object' || typeof (item as RuleJson).package !== 'string') {
        return {
          ok: false,
          rules: new Map(),
          rawJson: jsonText,
          entries: [],
          error: 'The rule file has errors, cannot be loaded',
        };
      }
      const ruleEntry = item as RuleJson;
      const pkg = ruleEntry.package.trim();
      if (!pkg) {
        return {
          ok: false,
          rules: new Map(),
          rawJson: jsonText,
          entries: [],
          error: 'The rule file has errors, cannot be loaded',
        };
      }
      entries.push(ruleEntry);
      rules.set(pkg.toLowerCase(), new Rule(ruleEntry));
    }

    return {
      ok: true,
      rules,
      rawJson: jsonText,
      entries,
    };
  } catch {
    return {
      ok: false,
      rules: new Map(),
      rawJson: jsonText,
      entries: [],
      error: 'The rule file has errors, cannot be loaded',
    };
  }
}

export class RuleSettings {
  private rules: Map<string, Rule> = new Map();
  private configData = '';
  private configPath = '';

  constructor() {
    const saved = localStorage.getItem(getStorageKey(CONSTANTS.KEY_CONFIG_DATA)) ?? '';
    const savedPath = localStorage.getItem(getStorageKey(CONSTANTS.KEY_CONFIG_PATH)) ?? '';
    this.configData = saved;
    this.configPath = savedPath;
    if (saved) {
      const res = parseRulesJson(saved);
      if (res.ok) {
        this.rules = res.rules;
      }
    }
  }

  public loadFromString(jsonText: string, sourceLabel: string): boolean {
    const res = parseRulesJson(jsonText);
    if (!res.ok) {
      return false;
    }
    this.rules = res.rules;
    this.configData = jsonText;
    this.configPath = sourceLabel;
    localStorage.setItem(getStorageKey(CONSTANTS.KEY_CONFIG_DATA), jsonText);
    localStorage.setItem(getStorageKey(CONSTANTS.KEY_CONFIG_PATH), sourceLabel);
    window.dispatchEvent(new CustomEvent(CONSTANTS.ACTION_RULE_UPDATE));
    return true;
  }

  public clear(): void {
    this.rules = new Map();
    this.configData = '';
    this.configPath = '';
    localStorage.removeItem(getStorageKey(CONSTANTS.KEY_CONFIG_DATA));
    localStorage.removeItem(getStorageKey(CONSTANTS.KEY_CONFIG_PATH));
    window.dispatchEvent(new CustomEvent(CONSTANTS.ACTION_RULE_UPDATE));
  }

  public getManagedApps(): string[] {
    return Array.from(this.rules.keys());
  }

  public getRuleData(): string {
    return this.configData;
  }

  public getConfigPath(): string {
    return this.configPath;
  }

  public getRule(packageName: string): Rule | null {
    if (!packageName || this.rules.size === 0) {
      return null;
    }
    return this.rules.get(packageName.toLowerCase()) ?? null;
  }

  public getAllRules(): Rule[] {
    return Array.from(this.rules.values());
  }
}
