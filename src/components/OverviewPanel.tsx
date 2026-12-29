import React from 'react';
import { Download, FileUp, RotateCcw, ShieldCheck, ShieldOff } from 'lucide-react';
import { Rule } from '../core/ruleModels';

interface OverviewPanelProps {
  serviceEnabled: boolean;
  onToggleService: () => void;
  configPath: string;
  configError: string | null;
  rawJson: string;
  onRawJsonChange: (next: string) => void;
  onApplyRawJson: () => void;
  onTriggerFilePicker: () => void;
  onLoadBundledRules: () => void;
  onExportJson: () => void;
  onClearRules: () => void;
  rules: Rule[];
  lastBroadcastAt: string | null;
}

export const OverviewPanel: React.FC<OverviewPanelProps> = ({
  serviceEnabled,
  onToggleService,
  configPath,
  configError,
  rawJson,
  onRawJsonChange,
  onApplyRawJson,
  onTriggerFilePicker,
  onLoadBundledRules,
  onExportJson,
  onClearRules,
  rules,
  lastBroadcastAt,
}) => {
  const customRuleCount = rules.reduce((acc, r) => acc + r.customRules.size, 0);
  const defaultRuleCount = rules.filter((r) => r.type === 'default').length;

  return (
    <div className="space-y-8">
      {/* Control Actions & Service Status */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
        <div className="lg:col-span-7 bg-white border border-slate-200 rounded-xl p-6 flex flex-col justify-between gap-6">
          <div className="space-y-2">
            <p className="text-xs font-medium text-slate-500">
              Accessibility Control · com.vindroid.skipads
            </p>
            <h1 className="text-2xl font-semibold tracking-tight text-slate-900 text-balance">
              Ad-Skipping Rule Configuration & Service Control
            </h1>
            <p className="text-sm text-slate-600 leading-relaxed max-w-2xl">
              Load a JSON ruleset to match launch splash ads and update dialogs across target Android packages, authorize the accessibility service listener, and test rule execution in the simulator.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3 pt-2 border-t border-slate-100">
            <button
              type="button"
              onClick={onTriggerFilePicker}
              className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-white bg-violet-700 hover:bg-violet-800 rounded-lg transition-colors cursor-pointer whitespace-nowrap shrink-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-violet-700"
            >
              <FileUp className="w-4 h-4" />
              Select rule config
            </button>

            <button
              type="button"
              onClick={onToggleService}
              className={`inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium rounded-lg border transition-colors cursor-pointer whitespace-nowrap shrink-0 focus-visible:outline-2 focus-visible:outline-offset-2 ${
                serviceEnabled
                  ? 'bg-teal-50 text-teal-800 border-teal-200 hover:bg-teal-100 focus-visible:outline-teal-700'
                  : 'bg-white text-slate-800 border-slate-300 hover:bg-slate-50 focus-visible:outline-slate-700'
              }`}
            >
              {serviceEnabled ? (
                <ShieldCheck className="w-4 h-4 text-teal-700" />
              ) : (
                <ShieldOff className="w-4 h-4 text-slate-500" />
              )}
              {serviceEnabled ? 'A11y service authorized' : 'Auth a11y service'}
            </button>

            <button
              type="button"
              onClick={onLoadBundledRules}
              className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-lg transition-colors cursor-pointer whitespace-nowrap shrink-0"
            >
              <RotateCcw className="w-4 h-4" />
              Load sample app_rules.json
            </button>
          </div>
        </div>

        {/* Service State & Metrics */}
        <div className="lg:col-span-5 bg-white border border-slate-200 rounded-xl p-6 flex flex-col justify-between gap-5">
          <div className="flex items-start justify-between gap-4">
            <div>
              <h2 className="text-sm font-semibold text-slate-900">Service State</h2>
              <p className="text-xs text-slate-500 mt-1">
                Web runtime mirrors Android SkipAdsService & SharedPreferences
              </p>
            </div>
            <span
              className={`text-xs font-medium px-2.5 py-1 rounded-md border whitespace-nowrap shrink-0 ${
                serviceEnabled
                  ? 'bg-teal-50 text-teal-800 border-teal-200'
                  : 'bg-slate-100 text-slate-600 border-slate-200'
              }`}
            >
              {serviceEnabled ? 'Enabled' : 'Disabled'}
            </span>
          </div>

          <dl className="grid grid-cols-2 gap-4 pt-4 border-t border-slate-100">
            <div>
              <dt className="text-xs text-slate-500">Managed Packages</dt>
              <dd className="text-2xl font-semibold text-slate-900 tabular-nums mt-1">
                {rules.length}
              </dd>
            </div>
            <div>
              <dt className="text-xs text-slate-500">Custom Rules</dt>
              <dd className="text-2xl font-semibold text-slate-900 tabular-nums mt-1">
                {customRuleCount}
              </dd>
            </div>
            <div>
              <dt className="text-xs text-slate-500">Default Rules (跳过)</dt>
              <dd className="text-2xl font-semibold text-slate-900 tabular-nums mt-1">
                {defaultRuleCount}
              </dd>
            </div>
            <div>
              <dt className="text-xs text-slate-500">Retry Window</dt>
              <dd className="text-2xl font-semibold text-slate-900 tabular-nums mt-1">
                200ms × 15
              </dd>
            </div>
          </dl>

          <div className="text-xs text-slate-500 pt-3 border-t border-slate-100 flex items-center justify-between gap-2">
            <span className="truncate">
              Rule file: {configPath || 'None loaded'}
            </span>
            {lastBroadcastAt && (
              <span className="tabular-nums shrink-0 text-slate-400">
                Updated {lastBroadcastAt}
              </span>
            )}
          </div>
        </div>
      </section>

      {/* Error Message matching MainActivity.java */}
      {configError && (
        <div
          role="alert"
          className="bg-red-50 border border-red-200 text-red-800 rounded-xl px-5 py-3.5 text-sm font-medium"
        >
          {configError}
        </div>
      )}

      {/* Raw Configuration Data Viewer & Editor */}
      <section className="bg-white border border-slate-200 rounded-xl overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-200 flex flex-wrap items-center justify-between gap-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Rule Configuration Data</h2>
            <p className="text-xs text-slate-500 mt-0.5">
              JSON array persisted locally and broadcast via RULE_UPDATE
            </p>
          </div>

          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={onApplyRawJson}
              className="px-3.5 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors cursor-pointer whitespace-nowrap shrink-0"
            >
              Apply JSON
            </button>
            <button
              type="button"
              onClick={onExportJson}
              disabled={!rawJson.trim()}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 disabled:opacity-40 disabled:cursor-not-allowed rounded-lg transition-colors cursor-pointer whitespace-nowrap shrink-0"
            >
              <Download className="w-3.5 h-3.5" />
              Export JSON
            </button>
            <button
              type="button"
              onClick={onClearRules}
              disabled={!rawJson.trim()}
              className="px-3.5 py-2 text-xs font-medium text-slate-600 hover:text-red-700 hover:bg-red-50 disabled:opacity-40 disabled:cursor-not-allowed rounded-lg transition-colors cursor-pointer whitespace-nowrap shrink-0"
            >
              Clear
            </button>
          </div>
        </div>

        <div className="p-6">
          <textarea
            value={rawJson}
            onChange={(e) => onRawJsonChange(e.target.value)}
            spellCheck={false}
            aria-label="Rule configuration JSON"
            placeholder='[{"package": "com.test.app1", "rule": "default"}]'
            className="w-full h-72 font-mono text-xs leading-relaxed text-slate-800 bg-slate-50 border border-slate-200 rounded-lg p-4 focus:outline-none focus:ring-2 focus:ring-violet-600 focus:border-transparent resize-y"
          />
        </div>
      </section>
    </div>
  );
};
