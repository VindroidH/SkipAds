import React, { useEffect, useRef, useState } from 'react';
import { Play, RotateCcw, Trash2 } from 'lucide-react';
import { RuleSettings } from '../core/ruleSettings';
import {
  AccessibilityNode,
  ActionOutcome,
  ServiceLogEntry,
  SkipAdsServiceEngine,
} from '../core/skipAdsService';
import { SAMPLE_SCENARIOS, SimulationScenario } from '../core/presets';

interface SimulatorPanelProps {
  ruleSettings: RuleSettings;
  serviceEnabled: boolean;
  onToggleService: () => void;
  engine: SkipAdsServiceEngine;
}

export const SimulatorPanel: React.FC<SimulatorPanelProps> = ({
  ruleSettings,
  serviceEnabled,
  onToggleService,
  engine,
}) => {
  const [selectedScenarioId, setSelectedScenarioId] = useState<string>(SAMPLE_SCENARIOS[0].id);
  const [packageName, setPackageName] = useState(SAMPLE_SCENARIOS[0].packageName);
  const [className, setClassName] = useState(SAMPLE_SCENARIOS[0].className);
  const [windowId, setWindowId] = useState(SAMPLE_SCENARIOS[0].windowId);
  const [delayedMs, setDelayedMs] = useState(SAMPLE_SCENARIOS[0].delayedAppearanceMs);
  const [nodes, setNodes] = useState<AccessibilityNode[]>(SAMPLE_SCENARIOS[0].nodes);

  const [renderedNodes, setRenderedNodes] = useState<AccessibilityNode[]>(SAMPLE_SCENARIOS[0].nodes);
  const [adDismissed, setAdDismissed] = useState(false);
  const [lastOutcome, setLastOutcome] = useState<ActionOutcome | null>(null);
  const [logs, setLogs] = useState<ServiceLogEntry[]>([]);
  const [running, setRunning] = useState(false);

  const latestNodesRef = useRef<AccessibilityNode[]>(renderedNodes);
  const delayTimerRef = useRef<number | null>(null);

  useEffect(() => {
    latestNodesRef.current = renderedNodes;
  }, [renderedNodes]);

  useEffect(() => {
    return () => {
      if (delayTimerRef.current !== null) {
        window.clearTimeout(delayTimerRef.current);
      }
      engine.clearTimers();
    };
  }, [engine]);

  const applyScenario = (scenario: SimulationScenario) => {
    if (delayTimerRef.current !== null) {
      window.clearTimeout(delayTimerRef.current);
      delayTimerRef.current = null;
    }
    engine.clearTimers();
    setSelectedScenarioId(scenario.id);
    setPackageName(scenario.packageName);
    setClassName(scenario.className);
    setWindowId(scenario.windowId);
    setDelayedMs(scenario.delayedAppearanceMs);
    setNodes(scenario.nodes);
    setRenderedNodes(scenario.delayedAppearanceMs > 0 ? [scenario.nodes[0]] : scenario.nodes);
    setAdDismissed(false);
    setLastOutcome(null);
    setRunning(false);
  };

  const handleDispatchEvent = () => {
    if (delayTimerRef.current !== null) {
      window.clearTimeout(delayTimerRef.current);
      delayTimerRef.current = null;
    }
    engine.clearTimers();
    setAdDismissed(false);
    setLastOutcome(null);

    const initialNodes = delayedMs > 0 ? nodes.slice(0, 1) : nodes;
    setRenderedNodes(initialNodes);
    latestNodesRef.current = initialNodes;

    if (delayedMs > 0) {
      setRunning(true);
      delayTimerRef.current = window.setTimeout(() => {
        setRenderedNodes(nodes);
        latestNodesRef.current = nodes;
      }, delayedMs);
    }

    engine.onAccessibilityEvent(
      {
        packageName,
        className,
        windowId,
        eventType: 'TYPE_WINDOW_STATE_CHANGED',
        nodes: initialNodes,
      },
      ruleSettings,
      serviceEnabled,
      (entry) => {
        setLogs((prev) => [entry, ...prev].slice(0, 80));
      },
      (outcome) => {
        setRunning(false);
        setLastOutcome(outcome);
        if (outcome.matched) {
          setAdDismissed(true);
        }
      },
      () => latestNodesRef.current
    );
  };

  const handleResetCache = () => {
    engine.resetWindowCache();
    setAdDismissed(false);
    setLastOutcome(null);
    setRunning(false);
    setLogs((prev) => [
      {
        id: `${Date.now()}-reset`,
        timestamp: new Date().toTimeString().slice(0, 8),
        level: 'info',
        message: '[SkipAdsService] Cleared triggered windowId cache',
      },
      ...prev,
    ]);
  };

  const handleNodeTextChange = (idx: number, nextText: string) => {
    const updated = nodes.map((n, i) => (i === idx ? { ...n, text: nextText } : n));
    setNodes(updated);
    setRenderedNodes(updated);
  };

  const handleNodeClickableToggle = (idx: number) => {
    const updated = nodes.map((n, i) =>
      i === idx ? { ...n, clickable: !n.clickable } : n
    );
    setNodes(updated);
    setRenderedNodes(updated);
  };

  const matchedRule = ruleSettings.getRule(packageName);

  return (
    <div className="space-y-6">
      {/* Top Scenario & Event Controls */}
      <section className="bg-white border border-slate-200 rounded-xl p-6 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900">
              SkipAdsService Event Simulator
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Simulates AccessibilityEvent dispatch, windowId deduplication, 200ms × 15 retry polling, and click/gesture/back actions.
            </p>
          </div>

          <div className="flex items-center gap-2.5">
            {!serviceEnabled && (
              <button
                type="button"
                onClick={onToggleService}
                className="px-3.5 py-2 text-xs font-medium text-amber-800 bg-amber-50 border border-amber-200 hover:bg-amber-100 rounded-lg transition-colors cursor-pointer whitespace-nowrap"
              >
                Authorize Service to Test
              </button>
            )}
            <button
              type="button"
              onClick={handleResetCache}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 rounded-lg transition-colors cursor-pointer whitespace-nowrap"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              Reset Window Cache
            </button>
            <button
              type="button"
              onClick={handleDispatchEvent}
              className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-medium text-white bg-violet-700 hover:bg-violet-800 rounded-lg transition-colors cursor-pointer whitespace-nowrap"
            >
              <Play className="w-3.5 h-3.5" />
              Dispatch Window Event
            </button>
          </div>
        </div>

        {/* Scenario Selector Tabs */}
        <div className="flex flex-wrap items-center gap-2">
          {SAMPLE_SCENARIOS.map((sc) => (
            <button
              key={sc.id}
              type="button"
              onClick={() => applyScenario(sc)}
              className={`px-3 py-1.5 text-xs font-medium rounded-lg border transition-colors cursor-pointer whitespace-nowrap ${
                selectedScenarioId === sc.id
                  ? 'bg-slate-900 text-white border-slate-900'
                  : 'bg-slate-50 text-slate-700 border-slate-200 hover:bg-slate-100'
              }`}
            >
              {sc.label}
            </button>
          ))}
        </div>

        {/* Event Payload Inputs */}
        <div className="grid grid-cols-1 md:grid-cols-12 gap-4 pt-2 border-t border-slate-100">
          <div className="md:col-span-4">
            <label className="block text-xs font-medium text-slate-600 mb-1">
              Event Package Name
            </label>
            <input
              type="text"
              value={packageName}
              onChange={(e) => setPackageName(e.target.value)}
              className="w-full px-3 py-2 font-mono text-xs bg-slate-50 border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-violet-600"
            />
          </div>
          <div className="md:col-span-4">
            <label className="block text-xs font-medium text-slate-600 mb-1">
              Event Class Name
            </label>
            <input
              type="text"
              value={className}
              onChange={(e) => setClassName(e.target.value)}
              className="w-full px-3 py-2 font-mono text-xs bg-slate-50 border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-violet-600"
            />
          </div>
          <div className="md:col-span-2">
            <label className="block text-xs font-medium text-slate-600 mb-1">
              Window ID
            </label>
            <input
              type="number"
              value={windowId}
              onChange={(e) => setWindowId(Number(e.target.value) || 0)}
              className="w-full px-3 py-2 font-mono text-xs tabular-nums bg-slate-50 border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-violet-600"
            />
          </div>
          <div className="md:col-span-2">
            <label className="block text-xs font-medium text-slate-600 mb-1">
              Node Delay (ms)
            </label>
            <input
              type="number"
              min={0}
              max={4000}
              step={200}
              value={delayedMs}
              onChange={(e) => setDelayedMs(Number(e.target.value) || 0)}
              className="w-full px-3 py-2 font-mono text-xs tabular-nums bg-slate-50 border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-violet-600"
            />
          </div>
        </div>
      </section>

      {/* Split View: Simulated Screen + Accessibility Nodes & Service Logs */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
        {/* Simulated Screen Frame */}
        <section className="lg:col-span-5 bg-white border border-slate-200 rounded-xl p-6 flex flex-col gap-4">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">Simulated App Window</h3>
            <span className="text-xs text-slate-500 font-mono">
              {matchedRule ? `Rule: ${matchedRule.type}` : 'No matching rule'}
            </span>
          </div>

          <div className="relative mx-auto w-full max-w-[360px] h-[440px] rounded-2xl border border-slate-300 bg-slate-900 overflow-hidden flex flex-col justify-between p-4 text-white">
            {/* Top Ad Bar */}
            <div className="flex items-center justify-between text-xs text-slate-300">
              <span className="font-mono truncate max-w-[200px]">{packageName}</span>
              <span className="font-mono tabular-nums">win#{windowId}</span>
            </div>

            {adDismissed ? (
              <div className="my-auto text-center space-y-2 px-4">
                <p className="text-base font-semibold text-teal-300">
                  {lastOutcome?.action === 'back'
                    ? 'Dialog Dismissed (GLOBAL_ACTION_BACK)'
                    : lastOutcome?.action === 'gesture_tap'
                    ? 'Ad Skipped via Gesture Tap'
                    : 'Ad Skipped via Node Click'}
                </p>
                <p className="text-xs text-slate-300">
                  Matched keyword "{lastOutcome?.keyword}" on attempt{' '}
                  <span className="tabular-nums font-mono">{lastOutcome?.attempt}</span>
                  {lastOutcome?.tapPoint && (
                    <span className="block font-mono mt-1 tabular-nums">
                      Tap coordinates: ({lastOutcome.tapPoint.x.toFixed(0)},{' '}
                      {lastOutcome.tapPoint.y.toFixed(0)})
                    </span>
                  )}
                </p>
              </div>
            ) : (
              <div className="relative flex-1 my-3 rounded-xl bg-slate-800 border border-slate-700 p-4 flex flex-col justify-between">
                {renderedNodes.map((node) => {
                  const isActionTarget =
                    node.text.includes('跳过') ||
                    node.text.includes('更新') ||
                    node.text.includes('广告');
                  return (
                    <div
                      key={node.id}
                      className={`rounded-lg px-3 py-2 text-xs ${
                        isActionTarget
                          ? 'self-end bg-slate-950/90 border border-slate-500 text-white font-medium'
                          : 'bg-slate-700/60 text-slate-200 my-auto text-center py-8'
                      }`}
                    >
                      <div>{node.text}</div>
                      <div className="text-[11px] font-mono text-slate-400 mt-1 tabular-nums">
                        {node.clickable ? 'clickable' : 'non-clickable'} · [
                        {node.bounds.left},{node.bounds.top},{node.bounds.right},
                        {node.bounds.bottom}]
                      </div>
                    </div>
                  );
                })}

                {running && (
                  <div className="text-xs font-mono text-amber-300 text-center">
                    Polling node tree every 200ms...
                  </div>
                )}
              </div>
            )}

            <div className="text-[11px] font-mono text-slate-400 truncate">
              {className}
            </div>
          </div>
        </section>

        {/* Node Tree Controls + Service Log Output */}
        <section className="lg:col-span-7 bg-white border border-slate-200 rounded-xl p-6 flex flex-col gap-5">
          <div>
            <h3 className="text-sm font-semibold text-slate-900 mb-3">
              Window Accessibility Nodes
            </h3>
            <div className="space-y-2.5">
              {nodes.map((node, idx) => (
                <div
                  key={node.id}
                  className="grid grid-cols-1 sm:grid-cols-12 gap-3 items-center p-3 bg-slate-50 border border-slate-200 rounded-lg"
                >
                  <div className="sm:col-span-3 font-mono text-xs text-slate-600 truncate">
                    {node.id}
                  </div>
                  <div className="sm:col-span-6">
                    <input
                      type="text"
                      value={node.text}
                      onChange={(e) => handleNodeTextChange(idx, e.target.value)}
                      aria-label={`Node text for ${node.id}`}
                      className="w-full px-2.5 py-1.5 text-xs bg-white border border-slate-200 rounded-md focus:outline-none focus:ring-2 focus:ring-violet-600"
                    />
                  </div>
                  <div className="sm:col-span-3 flex justify-end">
                    <button
                      type="button"
                      onClick={() => handleNodeClickableToggle(idx)}
                      className={`px-2.5 py-1 text-xs font-mono rounded-md border cursor-pointer ${
                        node.clickable
                          ? 'bg-teal-50 text-teal-800 border-teal-200'
                          : 'bg-white text-slate-600 border-slate-200'
                      }`}
                    >
                      {node.clickable ? 'clickable: true' : 'clickable: false'}
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="flex-1 flex flex-col min-h-[240px]">
            <div className="flex items-center justify-between mb-2">
              <h3 className="text-sm font-semibold text-slate-900">
                SkipAdsService Event Trace
              </h3>
              <button
                type="button"
                onClick={() => setLogs([])}
                disabled={logs.length === 0}
                className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-slate-900 disabled:opacity-40 cursor-pointer"
              >
                <Trash2 className="w-3.5 h-3.5" />
                Clear Log
              </button>
            </div>

            <div className="flex-1 bg-slate-950 text-slate-200 rounded-lg p-4 font-mono text-xs overflow-y-auto max-h-[260px] space-y-1.5">
              {logs.length === 0 ? (
                <p className="text-slate-500">
                  Click "Dispatch Window Event" to inspect SkipAdsService execution logs.
                </p>
              ) : (
                logs.map((entry) => (
                  <div key={entry.id} className="leading-relaxed break-all">
                    <span className="text-slate-500 tabular-nums mr-2">
                      {entry.timestamp}
                    </span>
                    <span
                      className={
                        entry.level === 'action'
                          ? 'text-teal-300'
                          : entry.level === 'warn'
                          ? 'text-amber-300'
                          : entry.level === 'info'
                          ? 'text-violet-300'
                          : 'text-slate-300'
                      }
                    >
                      {entry.message}
                    </span>
                  </div>
                ))
              )}
            </div>
          </div>
        </section>
      </div>
    </div>
  );
};
