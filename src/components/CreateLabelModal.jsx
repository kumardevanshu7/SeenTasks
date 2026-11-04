import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Check, X } from "lucide-react";
import { LABEL_COLORS, LABEL_COLOR_CATEGORIES } from "../lib/quickTaskService";

export default function CreateLabelModal({ open, onClose, onCreate }) {
  const [name, setName] = useState("");
  const [colorId, setColorId] = useState(LABEL_COLORS[0].id);
  const [activeCategory, setActiveCategory] = useState("all");

  useEffect(() => {
    if (!open) {
      setName("");
      setColorId(LABEL_COLORS[0].id);
      setActiveCategory("all");
    }
  }, [open]);

  const activeColor = LABEL_COLORS.find((c) => c.id === colorId) || LABEL_COLORS[0];
  const displayedCategories =
    activeCategory === "all"
      ? LABEL_COLOR_CATEGORIES
      : LABEL_COLOR_CATEGORIES.filter((c) => c.id === activeCategory);

  function submit(e) {
    e.preventDefault();
    const clean = name.trim();
    if (!clean) return;
    onCreate?.({ name: clean, color: colorId });
  }

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          className="modal-backdrop"
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          onClick={onClose}
        >
          <motion.form
            className="quick-delete-modal workspace-create-modal"
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 8 }}
            onClick={(e) => e.stopPropagation()}
            onSubmit={submit}
          >
            <div className="quick-delete-head">
              <div>
                <p className="eyebrow">Labels</p>
                <h2>Create label</h2>
              </div>
              <button type="button" className="icon-button" onClick={onClose} aria-label="Close">
                <X size={16} />
              </button>
            </div>

            <div className="quick-delete-body workspace-create-body">
              <label>
                Name
                <input
                  className="text-input"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="e.g. Urgent, Client, Draft"
                  maxLength={28}
                  autoFocus
                  required
                />
              </label>

              {/* Live Preview */}
              <div className="label-preview-row">
                <span className="label-preview-hint">Live preview:</span>
                <span
                  className="quick-task-label-chip is-static"
                  style={{
                    "--label-bg": activeColor.value,
                    "--label-ink": activeColor.ink,
                  }}
                >
                  {name.trim() || "Label preview"}
                </span>
                <span className="label-active-color-name" style={{ color: activeColor.ink }}>
                  {activeColor.name} · {activeColor.categoryName}
                </span>
              </div>

              {/* Categorized color picker */}
              <div className="workspace-color-field">
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "baseline" }}>
                  <span className="workspace-color-label">Label color</span>
                  <span style={{ fontSize: "11px", color: "var(--muted)", fontWeight: 500 }}>
                    {LABEL_COLORS.length} colors
                  </span>
                </div>

                {/* Category tabs */}
                <div className="label-category-tabs" role="tablist" aria-label="Color categories">
                  <button
                    type="button"
                    role="tab"
                    aria-selected={activeCategory === "all"}
                    className={`label-category-tab${activeCategory === "all" ? " is-active" : ""}`}
                    onClick={() => setActiveCategory("all")}
                  >
                    All ({LABEL_COLORS.length})
                  </button>
                  {LABEL_COLOR_CATEGORIES.map((cat) => (
                    <button
                      key={cat.id}
                      type="button"
                      role="tab"
                      aria-selected={activeCategory === cat.id}
                      className={`label-category-tab${activeCategory === cat.id ? " is-active" : ""}`}
                      onClick={() => setActiveCategory(cat.id)}
                    >
                      {cat.name} ({cat.colors.length})
                    </button>
                  ))}
                </div>

                {/* Swatches by category */}
                <div className="label-color-scroll-area">
                  {displayedCategories.map((cat) => (
                    <div key={cat.id} className="label-category-section">
                      <div className="label-category-title">
                        <span>{cat.name}</span>
                        <span className="label-category-count">{cat.colors.length} shades</span>
                      </div>
                      <div className="workspace-color-row" role="radiogroup" aria-label={cat.name}>
                        {cat.colors.map((c) => {
                          const selected = colorId === c.id;
                          return (
                            <button
                              key={c.id}
                              type="button"
                              role="radio"
                              aria-checked={selected}
                              aria-label={`${c.name} (${cat.name})`}
                              title={`${c.name} · ${cat.name}`}
                              className={`workspace-color-swatch${selected ? " is-selected" : ""}`}
                              style={{
                                background: c.value,
                                boxShadow: selected
                                  ? `0 0 0 2px var(--canvas, #fff), 0 0 0 3.5px ${c.ink}`
                                  : `inset 0 0 0 1px ${c.ink}33`,
                              }}
                              onClick={() => setColorId(c.id)}
                            >
                              {selected && (
                                <Check size={13} style={{ color: c.ink }} strokeWidth={2.8} />
                              )}
                            </button>
                          );
                        })}
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            </div>

            <div className="quick-delete-footer">
              <button type="button" className="button button-secondary" onClick={onClose}>
                Cancel
              </button>
              <button type="submit" className="button button-primary" disabled={!name.trim()}>
                Create label
              </button>
            </div>
          </motion.form>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
