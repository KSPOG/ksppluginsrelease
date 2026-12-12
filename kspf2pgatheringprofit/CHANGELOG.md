# KSP F2P Gathering Profit • dev builds

Verified with Source Loader 2.3.3 and Microbot 2.6.74. The in-game checklist in the README is still open. These notes describe cumulative changes since 0.0.35, including features already on dev before the descriptor updates.

## 0.0.36 • Production and training objectives

89 recipes and shared training objectives. Inventory production now handles quantity prompts immediately and limits retries after failed interactions. Early cooking remains restricted to 13 verified curves.

## 0.0.37 • Market risk screening

Optional history screening now accounts for ingredient volatility as well as output volatility. Timed-out lookups no longer stall the queue. Future-dated cached quotes are rejected.

## 0.0.38 • Verified trade accounting

Added fill validation and consistent receipt checks across live accounting and journal replay. Small unrelated balance increases cannot confirm a larger sale. Interrupted trades still require manual reconciliation.

## 0.0.39 • Adaptive pace history

Production and site histories now distinguish recent speed from total units divided by total sampled time. Scoring uses a shared confidence calculation with a minimum of three samples and one-hour expiry.

## 0.0.40 • Production and finance dashboards

Show details compares baseline, recent and historical rates with sample counts and scoring weight. Tracked costs distinguish produced from purchased or mixed holdings. Allocation totals are cached until stock changes.

## 0.0.41 • Multi-skill target progress

AUTO distinguishes unset, completed and temporarily unavailable skill goals. The skill panel totals remaining XP across all six supported targets. Pending deposits and GE work retain priority.

## 0.0.42 • Integration and compatibility

Recipe selection reuses skill and stock readings within one decision. Retained all 71 existing settings and all 89 recipes. Session comparisons are optional. Added setup, financial interpretation and recovery guidance.

## 0.0.43 • Cowhide tanning and recovery

- Two fixed tanning recipes bring the catalog to 91. Existing settings remain compatible.
- Added early swordfish cooking and restricted, estimated early salmon and redberry pie projections.
- Restored recent verified buys after restart and rechecked interrupted GE slots after banking.
- Live checks remain for Ellis, production widgets, cooking yields and interrupted trades.

## 0.0.44 • Bank, tanning and GE reliability

- Wait for the requested inventory count and fresh bank data before advancing. Reset production timers on return to banking.
- Reserve a coin slot when needed and confirm the entire Tan All batch before counting the output.
- Check collection results even when the API fails to acknowledge a click. Use slot-specific collection when any other slot is occupied. Verify unsold stock before relisting.
- Retained 91 recipes and 72 settings. Early salmon and redberry pie rates remain estimates.

## 0.0.45 • Cooking estimates, restock recovery and bank confirmation

Early salmon and redberry pie projections use observed yields after 20 reconciled attempts at the same level. The existing opt-in and owned-stock restrictions remain. Each recipe purchase now requires an exact stock increase before accounting or repricing. Saved history retains verified purchases across interrupted restocks and rejects invalid quantities and overflowing cash totals before writing. Production and GE transfers wait for both the requested inventory count and a fresh bank update.

## 0.0.46 • Stock reconciliation and batch completion

GE recovery watches the interrupted slot throughout the bank refresh. Full and partial sales require matching stock and receipt changes. New attributed journal entries reject inconsistent stock and consideration. Transfers check the matching bank stack, including unnoted bank IDs for noted deposits. Approved batches retain control through production and reconcile split input changes and late outputs. Early salmon and redberry pie estimates retain separate session samples for each food and level.

## 0.0.47 • GE refunds, batch inputs and cooking thresholds

Each settled offer releases its recovery marker. Buys also require matching net coin spend, including a full refund for zero fills. Journal retries with conflicting checksums and new batches with insufficient opening stock are rejected. Production verifies secondary ingredients, baked food burns and individual deposit stacks. Range estimates no longer round up to guaranteed success a level early for bread, sardine, pike or meat pie.

## 0.0.48 • Interrupted writes and production recovery

Saved history stages verified events before appending and recovers matching partial rows once. Production checkpoints retain the most recent reconciled counts across restarts. A failed trade write pauses GE activity. Bank checks flag reversed and excessive stack changes. All 16 range recipes now reconcile cooked and burnt items. Early salmon and redberry pie samples update within a batch and exclude intervals that cross a level.
