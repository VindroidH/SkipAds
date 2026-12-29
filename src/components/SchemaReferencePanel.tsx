import React from 'react';

export const SchemaReferencePanel: React.FC = () => {
  return (
    <div className="space-y-8 max-w-4xl">
      <section className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
        <h2 className="text-lg font-semibold text-slate-900">Rule Configuration Schema</h2>
        <p className="text-sm text-slate-600 leading-relaxed">
          SkipAds reads a JSON array of package rule objects. Each item targets an Android package name using either the built-in default rule (keyword <code className="font-mono text-xs bg-slate-100 px-1.5 py-0.5 rounded">跳过</code> with <code className="font-mono text-xs bg-slate-100 px-1.5 py-0.5 rounded">click</code>) or an array of custom rules.
        </p>

        <div className="overflow-x-auto pt-2">
          <table className="w-full text-left border-collapse text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs font-medium text-slate-500">
                <th className="py-2.5 pr-4">Field</th>
                <th className="py-2.5 pr-4">Type</th>
                <th className="py-2.5">Description</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 text-xs">
              <tr>
                <td className="py-3 pr-4 font-mono font-medium text-slate-900">package</td>
                <td className="py-3 pr-4 font-mono text-slate-600">String</td>
                <td className="py-3 text-slate-600">Required. Android application package name.</td>
              </tr>
              <tr>
                <td className="py-3 pr-4 font-mono font-medium text-slate-900">rule</td>
                <td className="py-3 pr-4 font-mono text-slate-600">String</td>
                <td className="py-3 text-slate-600">
                  Required. Either <code className="font-mono">default</code> or <code className="font-mono">custom</code>.
                </td>
              </tr>
              <tr>
                <td className="py-3 pr-4 font-mono font-medium text-slate-900">custom_rules</td>
                <td className="py-3 pr-4 font-mono text-slate-600">Array</td>
                <td className="py-3 text-slate-600">Required when <code className="font-mono">rule</code> is <code className="font-mono">custom</code>.</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
        <h3 className="text-base font-semibold text-slate-900">Custom Rule Entry Fields</h3>
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs font-medium text-slate-500">
                <th className="py-2.5 pr-4">Field</th>
                <th className="py-2.5 pr-4">Type</th>
                <th className="py-2.5">Description</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 text-xs">
              <tr>
                <td className="py-3 pr-4 font-mono font-medium text-slate-900">keyword</td>
                <td className="py-3 pr-4 font-mono text-slate-600">String</td>
                <td className="py-3 text-slate-600">Optional. Triggered node text substring. Default: <code className="font-mono">跳过</code>.</td>
              </tr>
              <tr>
                <td className="py-3 pr-4 font-mono font-medium text-slate-900">class</td>
                <td className="py-3 pr-4 font-mono text-slate-600">String</td>
                <td className="py-3 text-slate-600">Optional. Activity or Dialog class name filter. Empty matches any class.</td>
              </tr>
              <tr>
                <td className="py-3 pr-4 font-mono font-medium text-slate-900">action</td>
                <td className="py-3 pr-4 font-mono text-slate-600">String</td>
                <td className="py-3 text-slate-600">
                  Optional. <code className="font-mono">click</code> (clicks view or taps center bounds) or <code className="font-mono">back</code> (global back). Default: <code className="font-mono">click</code>.
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <pre className="bg-slate-950 text-slate-200 rounded-lg p-4 font-mono text-xs overflow-x-auto leading-relaxed">
{`[
  { "package": "com.test.app1", "rule": "default" },
  {
    "package": "com.test.app2",
    "rule": "custom",
    "custom_rules": [
      { "keyword": "以后再说", "class": "com.test.app2.MainActivity", "action": "click" },
      { "keyword": "马上更新", "action": "back" }
    ]
  }
]`}
        </pre>
      </section>
    </div>
  );
};
