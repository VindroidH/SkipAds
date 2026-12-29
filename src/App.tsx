import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CONSTANTS } from './core/constants';
import { BUNDLED_APP_RULES } from './core/presets';
import { Rule, RuleJson } from './core/ruleModels';
import { parseRulesJson, RuleSettings } from './core/ruleSettings';
import { SkipAdsServiceEngine } from './core/skipAdsService';
import { OverviewPanel } from './components/OverviewPanel';
import { RuleTablePanel } from './components/RuleTablePanel';
import { SimulatorPanel } from './components/SimulatorPanel';
import { SchemaReferencePanel } from './components/SchemaReferencePanel';

type ActiveTab = 'overview' | 'rules' | 'simulator' | 'schema';

const A11Y_STORAGE_KEY = `${CONSTANTS.SP_APP_CONFIG}:${CONSTANTS.KEY_A11Y_ENABLED}`;

export function App() {
  const ruleSettings = useMemo(() => new RuleSettings(), []);
  const serviceEngine = useMemo(() => new SkipAdsServiceEngine(), []);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const [activeTab, setActiveTab] = useState<ActiveTab>('overview');
  const [serviceEnabled, setServiceEnabled] = useState<boolean>(() => {
    const saved = localStorage.getItem(A11Y_STORAGE_KEY);
    return saved === null ? true : saved === 'true';
  });

  const [rawJson, setRawJson] = useState<string>(() => {
    const existing = ruleSettings.getRuleData();
    if (existing) return existing;
    const bundledText = JSON.stringify(BUNDLED_APP_RULES, null, 2);
    ruleSettings.loadFromString(bundledText, 'AppRules/app_rules.json');
    return bundledText;
  });

  const [configPath, setConfigPath] = useState<string>(() => ruleSettings.getConfigPath());
  const [configError, setConfigError] = useState<string | null>(null);
  const [rules, setRules] = useState<Rule[]>(() => ruleSettings.getAllRules());
  const [entries, setEntries] = useState<RuleJson[]>(() => {
    const res = parseRulesJson(ruleSettings.getRuleData());
    return res.ok ? res.entries : [];
  });
  const [lastBroadcastAt, setLastBroadcastAt] = useState<string | null>(null);

  const syncFromSettings = useCallback(() => {
    setRules(ruleSettings.getAllRules());
    setConfigPath(ruleSettings.getConfigPath());
    const res = parseRulesJson(ruleSettings.getRuleData());
    setEntries(res.ok ? res.entries : []);
  }, [ruleSettings]);

  useEffect(() => {
    const onRuleUpdate = () => {
      syncFromSettings();
      serviceEngine.resetWindowCache();
      setLastBroadcastAt(new Date().toTimeString().slice(0, 8));
    };
    window.addEventListener(CONSTANTS.ACTION_RULE_UPDATE, onRuleUpdate);
    return () => window.removeEventListener(CONSTANTS.ACTION_RULE_UPDATE, onRuleUpdate);
  }, [serviceEngine, syncFromSettings]);

  const handleToggleService = () => {
    const next = !serviceEnabled;
    setServiceEnabled(next);
    localStorage.setItem(A11Y_STORAGE_KEY, String(next));
  };

  const handleTriggerFilePicker = () => {
    fileInputRef.current?.click();
  };

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const content = typeof reader.result === 'string' ? reader.result : '';
      const ok = ruleSettings.loadFromString(content, file.name);
      if (ok) {
        setRawJson(content);
        setConfigError(null);
      } else {
        setConfigPath(file.name);
        setConfigError('The rule file has errors, cannot be loaded');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const handleApplyRawJson = () => {
    const ok = ruleSettings.loadFromString(rawJson, configPath || 'Inline Editor');
    if (ok) {
      setConfigError(null);
    } else {
      setConfigError('The rule file has errors, cannot be loaded');
    }
  };

  const handleLoadBundledRules = () => {
    const bundledText = JSON.stringify(BUNDLED_APP_RULES, null, 2);
    ruleSettings.loadFromString(bundledText, 'AppRules/app_rules.json');
    setRawJson(bundledText);
    setConfigError(null);
  };

  const handleSaveEntries = (nextEntries: RuleJson[], sourceLabel = 'Rule Table Editor') => {
    const formatted = JSON.stringify(nextEntries, null, 2);
    const ok = ruleSettings.loadFromString(formatted, sourceLabel);
    if (ok) {
      setRawJson(formatted);
      setConfigError(null);
    }
  };

  const handleClearRules = () => {
    ruleSettings.clear();
    setRawJson('');
    setConfigError(null);
  };

  const handleExportJson = () => {
    const blob = new Blob([rawJson], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'app_rules.json';
    link.click();
    URL.revokeObjectURL(url);
  };

  const navItems: { id: ActiveTab; label: string }[] = [
    { id: 'overview', label: 'Overview' },
    { id: 'rules', label: 'Rule Table' },
    { id: 'simulator', label: 'Simulator' },
    { id: 'schema', label: 'Rule Schema' },
  ];

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 flex flex-col">
      <input
        ref={fileInputRef}
        type="file"
        accept=".json,application/json"
        onChange={handleFileChange}
        className="hidden"
        aria-hidden="true"
      />

      {/* 3-Zone Top Bar Contract */}
      <header className="bg-white border-b border-slate-200">
        <div className="max-w-6xl mx-auto px-6 h-16 flex items-center justify-between gap-8">
          <a
            href="#top"
            onClick={(e) => {
              e.preventDefault();
              setActiveTab('overview');
            }}
            className="text-lg font-bold tracking-tight text-slate-900 whitespace-nowrap shrink-0"
          >
            SkipAds
          </a>

          <nav className="hidden md:flex items-center gap-6 text-sm font-medium">
            {navItems.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => setActiveTab(item.id)}
                className={`py-1 transition-colors cursor-pointer whitespace-nowrap shrink-0 border-b-2 ${
                  activeTab === item.id
                    ? 'text-slate-900 border-violet-700'
                    : 'text-slate-500 border-transparent hover:text-slate-900'
                }`}
              >
                {item.label}
              </button>
            ))}
          </nav>

          <div className="flex items-center shrink-0">
            <button
              type="button"
              onClick={handleTriggerFilePicker}
              className="px-4 py-2 text-xs font-medium text-white bg-violet-700 hover:bg-violet-800 rounded-lg transition-colors cursor-pointer whitespace-nowrap shrink-0"
            >
              Select rule config
            </button>
          </div>
        </div>

        {/* Mobile navigation row */}
        <div className="md:hidden border-t border-slate-100 px-6 py-2 flex items-center gap-4 overflow-x-auto">
          {navItems.map((item) => (
            <button
              key={item.id}
              type="button"
              onClick={() => setActiveTab(item.id)}
              className={`text-xs font-medium py-1 whitespace-nowrap shrink-0 border-b-2 cursor-pointer ${
                activeTab === item.id
                  ? 'text-slate-900 border-violet-700'
                  : 'text-slate-500 border-transparent'
              }`}
            >
              {item.label}
            </button>
          ))}
        </div>
      </header>

      <main className="flex-1 max-w-6xl w-full mx-auto px-6 py-8">
        {activeTab === 'overview' && (
          <OverviewPanel
            serviceEnabled={serviceEnabled}
            onToggleService={handleToggleService}
            configPath={configPath}
            configError={configError}
            rawJson={rawJson}
            onRawJsonChange={setRawJson}
            onApplyRawJson={handleApplyRawJson}
            onTriggerFilePicker={handleTriggerFilePicker}
            onLoadBundledRules={handleLoadBundledRules}
            onExportJson={handleExportJson}
            onClearRules={handleClearRules}
            rules={rules}
            lastBroadcastAt={lastBroadcastAt}
          />
        )}

        {activeTab === 'rules' && (
          <RuleTablePanel
            rules={rules}
            entries={entries}
            onSaveEntries={handleSaveEntries}
            onLoadBundledRules={handleLoadBundledRules}
          />
        )}

        {activeTab === 'simulator' && (
          <SimulatorPanel
            ruleSettings={ruleSettings}
            serviceEnabled={serviceEnabled}
            onToggleService={handleToggleService}
            engine={serviceEngine}
          />
        )}

        {activeTab === 'schema' && <SchemaReferencePanel />}
      </main>
    </div>
  );
}

export default App;
