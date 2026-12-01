import { useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { motion } from "framer-motion";
import { ArrowLeft, Gift, Plus, Search, Shield, Sparkles, Trophy, X } from "lucide-react";
import { useTaskStore } from "../store/useTaskStore";
import {
  ACHIEVEMENT_CATEGORIES,
  evaluateUnlockedIds,
  FLOW_ACHIEVEMENTS,
  getAchievementCategory,
} from "../lib/flowAchievements";

function ProgressRing({ earned, total }) {
  const size = 168;
  const stroke = 12;
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const pct = total === 0 ? 0 : Math.round((earned / total) * 100);
  const offset = c - (pct / 100) * c;
  return (
    <div className="achieve-hero-ring">
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} aria-hidden="true">
        <circle className="report-ring-track" cx={size / 2} cy={size / 2} r={r} fill="none" strokeWidth={stroke} />
        <circle
          className="report-ring-value"
          cx={size / 2}
          cy={size / 2}
          r={r}
          fill="none"
          strokeWidth={stroke}
          strokeDasharray={c}
          strokeDashoffset={offset}
          strokeLinecap="round"
          transform={`rotate(-90 ${size / 2} ${size / 2})`}
        />
      </svg>
      <div className="report-ring-label">
        <strong>
          {earned}/{total}
        </strong>
        <span>unlocked</span>
      </div>
    </div>
  );
}

export default function AchievementsPage() {
  const rawFollowFlows = useTaskStore((s) => s.followFlows);
  const followFlows = useMemo(() => rawFollowFlows || [], [rawFollowFlows]);
  const getStreakShields = useTaskStore((s) => s.getStreakShields);
  const streakShields = getStreakShields ? getStreakShields() : { remaining: 2 };
  const freshStartUnlocked = useTaskStore((s) => Boolean(s.freshStartUnlocked));
  const customRewards = useTaskStore((s) => s.customRewards) || {};
  const setCustomReward = useTaskStore((s) => s.setCustomReward);

  const [rewardModalAchieve, setRewardModalAchieve] = useState(null);
  const [rewardInput, setRewardInput] = useState("");
  const [activeCategory, setActiveCategory] = useState("all");
  const [searchQuery, setSearchQuery] = useState("");

  const unlocked = useMemo(
    () => evaluateUnlockedIds(followFlows, streakShields.usedDates || [], { freshStartUnlocked }),
    [followFlows, streakShields.usedDates, freshStartUnlocked]
  );
  const earned = FLOW_ACHIEVEMENTS.filter((a) => unlocked.has(a.id));
  const locked = FLOW_ACHIEVEMENTS.filter((a) => !unlocked.has(a.id));

  const normalizedQuery = searchQuery.trim().toLowerCase();
  const matchesFilter = (a) => {
    if (activeCategory !== "all" && getAchievementCategory(a.id) !== activeCategory) {
      return false;
    }
    if (normalizedQuery) {
      return (
        a.title.toLowerCase().includes(normalizedQuery) ||
        a.hint.toLowerCase().includes(normalizedQuery)
      );
    }
    return true;
  };
  const filteredEarned = earned.filter(matchesFilter);
  const filteredLocked = locked.filter(matchesFilter);

  function openRewardModal(achieve) {
    setRewardModalAchieve(achieve);
    setRewardInput(customRewards[achieve.id] || "");
  }

  function saveReward() {
    if (rewardModalAchieve) {
      setCustomReward(rewardModalAchieve.id, rewardInput);
      setRewardModalAchieve(null);
    }
  }

  return (
    <div className="page narrow-page page-achievements">
      <div className="workspace-topbar">
        <Link to="/app/flows" className="workspace-back">
          <ArrowLeft size={16} /> Flows
        </Link>
      </div>

      <section className="achieve-hero">
        <p className="eyebrow">Everyday</p>
        <h1>Achievements</h1>
        <p>Win a tab, keep a streak, climb the board — {earned.length} of {FLOW_ACHIEVEMENTS.length} so far.</p>
        <ProgressRing earned={earned.length} total={FLOW_ACHIEVEMENTS.length} />
      </section>

      {/* Streak Shield Status Banner */}
      <section className="streak-shield-card" aria-label="Streak Shields">
        <div className="streak-shield-icon">
          <Shield size={24} />
        </div>
        <div className="streak-shield-info">
          <strong>
            {streakShields.remaining} Streak Shield{streakShields.remaining === 1 ? "" : "s"} Available
          </strong>
          <p>
            Emergency pass: Protects your daily streak if a busy day or travel prevents you from finishing.
          </p>
        </div>
        <div className="streak-shield-pills">
          <span className={`streak-shield-pill${streakShields.remaining >= 1 ? " is-active" : ""}`}>
            🛡️ Shield 1
          </span>
          <span className={`streak-shield-pill${streakShields.remaining >= 2 ? " is-active" : ""}`}>
            🛡️ Shield 2
          </span>
        </div>
      </section>

      <div className="achieve-filter-bar">
        <div className="achieve-search-wrap">
          <Search size={14} className="achieve-search-icon" aria-hidden="true" />
          <input
            type="search"
            className="text-input achieve-search-input"
            placeholder="Search 250 achievements…"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            aria-label="Search achievements"
          />
          {searchQuery && (
            <button
              type="button"
              className="achieve-search-clear"
              onClick={() => setSearchQuery("")}
              aria-label="Clear search"
            >
              <X size={13} />
            </button>
          )}
        </div>
        <div className="achieve-category-tabs" role="tablist" aria-label="Achievement categories">
          {ACHIEVEMENT_CATEGORIES.map((cat) => (
            <button
              key={cat.id}
              type="button"
              role="tab"
              aria-selected={activeCategory === cat.id}
              className={`achieve-category-pill${activeCategory === cat.id ? " is-active" : ""}`}
              onClick={() => setActiveCategory(cat.id)}
            >
              {cat.label}
            </button>
          ))}
        </div>
      </div>

      <section className="flow-section" aria-label="Unlocked">
        <div className="flow-list-head">
          <div>
            <h2>Unlocked</h2>
            <p className="flow-section-sub">Badges you’ve already earned · Tap to set or view custom rewards</p>
          </div>
        </div>
        {filteredEarned.length === 0 ? (
          <p className="flow-section-empty">
            {earned.length === 0
              ? "None yet — finish a category tab today to unlock First win, or wipe out for Fresh new start."
              : "No unlocked badges match this filter."}
          </p>
        ) : (
          <div className="achieve-page-grid">
            {filteredEarned.map((a, idx) => {
              const reward = customRewards[a.id];
              const isFresh = a.id === "fresh-new-start";
              return (
                <motion.article
                  key={a.id}
                  initial={{ opacity: 0, y: 8, scale: 0.98 }}
                  animate={{ opacity: 1, y: 0, scale: 1 }}
                  transition={{ duration: 0.22, delay: Math.min(idx * 0.03, 0.24) }}
                  className={`achieve-page-card is-earned is-clickable${isFresh ? " is-fresh-start" : ""}`}
                  onClick={() => openRewardModal(a)}
                  title="Click to set custom reward"
                >
                  {isFresh ? <Sparkles size={20} aria-hidden="true" /> : <Trophy size={20} aria-hidden="true" />}
                  <strong>{a.title}</strong>
                  <span>{a.hint}</span>
                  {reward ? (
                    <span className="achieve-reward-tag" title="Custom Reward">
                      <Gift size={12} /> {reward}
                    </span>
                  ) : (
                    <span className="achieve-add-reward-hint">
                      <Plus size={11} /> Add reward
                    </span>
                  )}
                </motion.article>
              );
            })}
          </div>
        )}
      </section>

      <section className="flow-section" aria-label="Locked">
        <div className="flow-list-head">
          <div>
            <h2>Still locked</h2>
            <p className="flow-section-sub">
              {filteredLocked.length} {activeCategory === "all" && !normalizedQuery ? "left to chase" : "matching"} · Tap to attach milestone target reward
            </p>
          </div>
        </div>
        {filteredLocked.length === 0 ? (
          <p className="flow-section-empty">No locked badges match this filter.</p>
        ) : (
          <div className="achieve-page-grid">
            {filteredLocked.map((a) => {
              const reward = customRewards[a.id];
              return (
                <article
                  key={a.id}
                  className="achieve-page-card is-clickable"
                  onClick={() => openRewardModal(a)}
                  title="Click to set target reward"
                >
                  <Trophy size={20} aria-hidden="true" />
                  <strong>{a.title}</strong>
                  <span>{a.hint}</span>
                  {reward && (
                    <span className="achieve-reward-tag is-pending" title="Reward when unlocked">
                      <Gift size={12} /> {reward}
                    </span>
                  )}
                </article>
              );
            })}
          </div>
        )}
      </section>

      {/* Custom Reward Modal */}
      {rewardModalAchieve && (
        <div className="modal-backdrop" onClick={() => setRewardModalAchieve(null)}>
          <div className="modal-card achieve-reward-modal" onClick={(e) => e.stopPropagation()}>
            <div className="modal-head">
              <div className="achieve-reward-head-title">
                <Gift size={18} />
                <h3>Set Milestone Reward</h3>
              </div>
              <button
                type="button"
                className="icon-button"
                onClick={() => setRewardModalAchieve(null)}
                aria-label="Close"
              >
                <X size={16} />
              </button>
            </div>
            <p className="achieve-reward-sub">
              For <strong>{rewardModalAchieve.title}</strong>: Treat yourself when you crush this milestone!
            </p>
            <input
              className="text-input"
              placeholder="e.g. Order sushi, Buy game, Take a relaxing afternoon..."
              value={rewardInput}
              onChange={(e) => setRewardInput(e.target.value)}
              maxLength={80}
              autoFocus
            />
            <div className="modal-actions">
              {customRewards[rewardModalAchieve.id] && (
                <button
                  type="button"
                  className="button button-ghost"
                  onClick={() => {
                    setCustomReward(rewardModalAchieve.id, "");
                    setRewardModalAchieve(null);
                  }}
                >
                  Clear Reward
                </button>
              )}
              <button
                type="button"
                className="button button-primary"
                onClick={saveReward}
              >
                Save Reward
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
