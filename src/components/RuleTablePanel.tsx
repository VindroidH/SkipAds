import React, { useMemo, useState } from 'react';
import { Plus, Search, Trash2 } from 'lucide-react';
import { Rule, RULE_DEFAULTS, RuleJson } from '../core/ruleModels';

interface RuleTablePanelProps {
  rules: Rule[];
  entries: RuleJson[];
  onSaveEntries: (nextEntries: RuleJson[], sourceLabel?: string) => void;
  onLoadBundledRules: () => void;
}

export const RuleTablePanel: React.FC<RuleTablePanelProps> = ({
  rules,
  entries,
  onSaveEntries,
  onLoadBundledRules,
}) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [typeFilter, setTypeFilter] = useState<'all' | 'custom' | 'default'>('all');

  const [newPkg, setNewPkg] = useState('');
  const [newType, setNewType] = useState<'default' | 'custom'>('custom');
  const [newKeyword, setNewKeyword] = useState('');
  const [newClass, setNewClass] = useState('');
  const [newAction, setNewAction] = useState<'click' | 'back'>('click');
  const [formError, setFormError] = useState<string | null>(null);

  const filteredRules = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return rules.filter((r) => {
      if (typeFilter !== 'all' && r.type !== typeFilter) return false;
      if (!q) return true;
      if (r.packageName.toLowerCase().includes(q)) return true;
      for (const cr of r.customRules.values()) {
        if (
          cr.keyword.toLowerCase().includes(q) ||
          cr.className.toLowerCase().includes(q) ||
          cr.action.toLowerCase().includes(q)
        ) {
          return true;
        }
      }
      return false;
    });
  }, [rules, searchQuery, typeFilter]);

  const handleAddRule = (e: React.FormEvent) => {
    e.preventDefault();
    const pkg = newPkg.trim();
    if (!pkg) {
      setFormError('Package name is required.');
      return;
    }
    setFormError(null);

    const existingIdx = entries.findIndex(
      (item) => item.package.trim().toLowerCase() === pkg.toLowerCase()
    );

    const nextEntries = [...entries];

    if (newType === 'default') {
      const entry: RuleJson = { package: pkg, rule: 'default' };
      if (existingIdx >= 0) {
        nextEntries[existingIdx] = entry;
      } else {
        nextEntries.push(entry);
      }
    } else {
      const customRuleObj: { keyword?: string; class?: string; action?: string } = {};
      if (newKeyword.trim()) customRuleObj.keyword = newKeyword.trim();
      if (newClass.trim()) customRuleObj.class = newClass.trim();
      if (newAction !== 'click' || (!newKeyword.trim() && !newClass.trim())) {
        customRuleObj.action = newAction;
      }

      if (existingIdx >= 0 && nextEntries[existingIdx].rule === 'custom') {
        const prevCustom = nextEntries[existingIdx].custom_rules ?? [];
        nextEntries[existingIdx] = {
          ...nextEntries[existingIdx],
          custom_rules: [...prevCustom, customRuleObj],
        };
      } else {
        nextEntries.push({
          package: pkg,
          rule: 'custom',
          custom_rules: [customRuleObj],
        });
      }
    }

    onSaveEntries(nextEntries, 'Rule Table Editor');
    setNewKeyword('');
    setNewClass('');
  };

  const handleDeletePackage = (pkg: string) => {
    const nextEntries = entries.filter(
      (item) => item.package.trim().toLowerCase() !== pkg.toLowerCase()
    );
    onSaveEntries(nextEntries, 'Rule Table Editor');
  };

  return (
    <div className="space-y-8">
      {/* Add / Append Rule Form */}
      <section className="bg-white border border-slate-200 rounded-xl p-6">
        <div className="mb-4">
          <h2 className="text-base font-semibold text-slate-900">Add or Append App Rule</h2>
          <p className="text-xs text-slate-500 mt-0.5">
            If the package already uses a custom rule, the new custom rule entry is appended to its list.
          </p>
        </div>

        <form onSubmit={handleAddRule} className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
          <div className="md:col-span-3">
            <label className="block text-xs font-medium text-slate-700 mb-1.5">
              Package Name
            </label>
            <input
              type="text"
              value={newPkg}
              onChange={(e) => setNewPkg(e.target.value)}
              placeholder="com.example.app"
              className="w-full px-3 py-2 text-sm bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-violet-600"
            />
          </div>

          <div className="md:col-span-2">
            <label className="block text-xs font-medium text-slate-700 mb-1.5">
              Rule Type
            </label>
            <select
              value={newType}
              onChange={(e) => setNewType(e.target.value as 'default' | 'custom')}
              className="w-full px-3 py-2 text-sm bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-violet-600"
            >
              <option value="custom">custom</option>
              <option value="default">default</option>
            </select>
          </div>

          <div className="md:col-span-2">
            <label className="block text-xs font-medium text-slate-700 mb-1.5">
              Keyword
            </label>
            <input
              type="text"
              value={newKeyword}
              onChange={(e) => setNewKeyword(e.target.value)}
              disabled={newType === 'default'}
              placeholder={RULE_DEFAULTS.DEFAULT_KEYWORD}
              className="w-full px-3 py-2 text-sm bg-white border border-slate-200 rounded-lg disabled:bg-slate-50 disabled:text-slate-400 focus:outline-none focus:ring-2 focus:ring-violet-600"
            />
          </div>

          <div className="md:col-span-2">
            <label className="block text-xs font-medium text-slate-700 mb-1.5">
              Activity / Dialog Class
            </label>
            <input
              type="text"
              value={newClass}
              onChange={(e) => setNewClass(e.target.value)}
              disabled={newType === 'default'}
              placeholder="Any class (optional)"
              className="w-full px-3 py-2 text-sm bg-white border border-slate-200 rounded-lg disabled:bg-slate-50 disabled:text-slate-400 focus:outline-none focus:ring-2 focus:ring-violet-600"
            />
          </div>

          <div className="md:col-span-1">
            <label className="block text-xs font-medium text-slate-700 mb-1.5">
              Action
            </label>
            <select
              value={newAction}
              onChange={(e) => setNewAction(e.target.value as 'click' | 'back')}
              disabled={newType === 'default'}
              className="w-full px-2.5 py-2 text-sm bg-white border border-slate-200 rounded-lg disabled:bg-slate-50 disabled:text-slate-400 focus:outline-none focus:ring-2 focus:ring-violet-600"
            >
              <option value="click">click</option>
              <option value="back">back</option>
            </select>
          </div>

          <div className="md:col-span-2">
            <button
              type="submit"
              className="w-full inline-flex items-center justify-center gap-1.5 px-4 py-2 text-sm font-medium text-white bg-violet-700 hover:bg-violet-800 rounded-lg transition-colors cursor-pointer whitespace-nowrap"
            >
              <Plus className="w-4 h-4" />
              Save Rule
            </button>
          </div>
        </form>

        {formError && <p className="text-xs text-red-600 mt-2">{formError}</p>}
      </section>

      {/* Parsed Rules Table */}
      <section className="bg-white border border-slate-200 rounded-xl overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-200 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <h2 className="text-base font-semibold text-slate-900">Parsed Rules</h2>
            <span className="text-xs text-slate-500 tabular-nums">
              {filteredRules.length} of {rules.length} packages
            </span>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <div className="relative">
              <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Filter package, class, keyword..."
                className="pl-9 pr-3 py-1.5 text-xs bg-slate-50 border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-violet-600 w-64"
              />
            </div>

            <div className="flex items-center gap-1 p-1 bg-slate-100 rounded-lg">
              {(['all', 'custom', 'default'] as const).map((tab) => (
                <button
                  key={tab}
                  type="button"
                  onClick={() => setTypeFilter(tab)}
                  className={`px-3 py-1 text-xs font-medium rounded-md transition-colors cursor-pointer whitespace-nowrap ${
                    typeFilter === tab
                      ? 'bg-white text-slate-900 shadow-sm'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  {tab === 'all' ? 'All' : tab}
                </button>
              ))}
            </div>
          </div>
        </div>

        {rules.length === 0 ? (
          <div className="p-12 text-center space-y-3">
            <p className="text-sm font-medium text-slate-900">No rules loaded</p>
            <p className="text-xs text-slate-500 max-w-md mx-auto">
              Import a JSON configuration file, add a rule above, or load the bundled sample ruleset from AppRules/app_rules.json.
            </p>
            <button
              type="button"
              onClick={onLoadBundledRules}
              className="inline-flex items-center px-4 py-2 text-xs font-medium text-white bg-violet-700 hover:bg-violet-800 rounded-lg transition-colors cursor-pointer"
            >
              Load sample app_rules.json
            </button>
          </div>
        ) : filteredRules.length === 0 ? (
          <div className="p-10 text-center text-sm text-slate-500">
            No rules match "{searchQuery}".
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-slate-200 bg-slate-50/70 text-xs font-medium text-slate-500">
                  <th className="py-3 px-6">Package</th>
                  <th className="py-3 px-4">Type</th>
                  <th className="py-3 px-4">Rule Details (Keyword · Class · Action)</th>
                  <th className="py-3 px-4">MD5 ID</th>
                  <th className="py-3 px-6 text-right">Remove</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 text-sm">
                {filteredRules.map((rule) => {
                  const customList = Array.from(rule.customRules.values());
                  return (
                    <tr key={rule.packageName} className="hover:bg-slate-50/60 align-top">
                      <td className="py-3.5 px-6 font-mono text-xs text-slate-900 whitespace-nowrap">
                        {rule.packageName}
                      </td>
                      <td className="py-3.5 px-4 text-xs font-medium text-slate-700 whitespace-nowrap">
                        {rule.type}
                      </td>
                      <td className="py-3.5 px-4">
                        {rule.type === 'default' ? (
                          <div className="text-xs text-slate-600 flex items-center gap-2">
                            <span className="font-medium text-slate-900">
                              {RULE_DEFAULTS.DEFAULT_KEYWORD}
                            </span>
                            <span aria-hidden="true">·</span>
                            <span>any class</span>
                            <span aria-hidden="true">·</span>
                            <span className="font-mono">click</span>
                          </div>
                        ) : (
                          <div className="space-y-1.5">
                            {customList.map((cr) => (
                              <div
                                key={cr.id}
                                className="text-xs text-slate-600 flex flex-wrap items-center gap-2"
                              >
                                <span className="font-medium text-slate-900">{cr.keyword}</span>
                                <span aria-hidden="true">·</span>
                                <span className="font-mono text-slate-600">
                                  {cr.className || 'any class'}
                                </span>
                                <span aria-hidden="true">·</span>
                                <span
                                  className={`font-mono font-medium ${
                                    cr.action === 'back' ? 'text-amber-700' : 'text-teal-700'
                                  }`}
                                >
                                  {cr.action}
                                </span>
                              </div>
                            ))}
                          </div>
                        )}
                      </td>
                      <td className="py-3.5 px-4 font-mono text-xs text-slate-400 tabular-nums">
                        {rule.type === 'default'
                          ? '—'
                          : customList.map((cr) => (
                              <div key={cr.id}>{cr.id.slice(0, 8)}</div>
                            ))}
                      </td>
                      <td className="py-3.5 px-6 text-right">
                        <button
                          type="button"
                          onClick={() => handleDeletePackage(rule.packageName)}
                          aria-label={`Remove ${rule.packageName}`}
                          className="p-1.5 text-slate-400 hover:text-red-600 rounded-md hover:bg-red-50 transition-colors cursor-pointer"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
};
