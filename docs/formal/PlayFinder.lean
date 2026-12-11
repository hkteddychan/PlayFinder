/-
  PlayFinder — formal invariants (Lean 4)
  These are the safety properties the app relies on. They are simple enough
  to prove without any Android dependency.

  Two layers are modelled:
  1. Android app invariants (grant expiry, push activity, watchlist cap,
     availability rendering).
  2. Server poller pipeline invariants, synced 2026-12-11 against
     `poller/diff.py`, `poller/gate.py`, `poller/seq.py` and
     `poller/cycle.py`: fetch, diff, gate dedup/backoff, sequence
     allocation, single-transaction persistence, notification filtering.

  Note: this file is not compiled by CI (no Lean toolchain is pinned in the
  repository), so treat it as a written specification of the invariants
  rather than as a machine-checked proof.
-/

namespace PlayFinder

/-- A slot's availability is a non-negative count. -/
structure Slot where
  available : Nat
  h : available ≥ 0 := by omega

/-- Push grant: granting N weeks moves the expiry strictly into the future. -/
def grantExpiry (now : Nat) (weeks : Nat) : Nat := now + weeks * 7 * 24 * 3600

theorem grantExpiry_future (now weeks : Nat) (h : weeks > 0) :
    grantExpiry now weeks > now := by
  unfold grantExpiry
  omega

/--
Push is active iff the grant is enabled and now is before the expiry.
This mirrors `Watchlist.pushActive` in `alerts/WatchlistStore.kt`.
-/
def pushActive (enabled : Bool) (now expiry : Nat) : Bool :=
  enabled && decide (now < expiry)

theorem pushActive_false_after_expiry (now : Nat) :
    pushActive true (grantExpiry now 1) (grantExpiry now 1) = false := by
  simp [pushActive]

theorem pushActive_false_when_disabled (now expiry : Nat) :
    pushActive false now expiry = false := by
  simp [pushActive]

theorem pushActive_true_before_expiry (now expiry : Nat) (h : now < expiry) :
    pushActive true now expiry = true := by
  simp [pushActive, h]

/-- Watchlist contains at most five venues (spec constraint). -/
def atMostFive (s : List Nat) : Prop := s.length ≤ 5

theorem atMostFive_tail (s : List Nat) (h : atMostFive s) :
    atMostFive s.tail := by
  unfold atMostFive at h
  cases s <;> simp_all
  omega

/--
Availability is "open" iff the count is above zero. The app renders an open
session with the theme's primary container colour and a full session with the
error container colour; there is no green/red pair in the code.
-/
def isOpen (available : Nat) : Bool := available > 0

theorem isOpen_zero : isOpen 0 = false := by simp [isOpen]
theorem isOpen_positive (n : Nat) (h : n > 0) : isOpen n = true := by
  simp [isOpen, h]

/-! ## Poller pipeline (server)

The poller round is fetch, diff, allocate, persist, notify
(`poller/cycle.py`). The definitions below mirror the production modules
named in each docstring; rule numbers (R15, R21, ...) are the identifiers
used in the Python sources.
-/

/-- Event kinds. `diff.py` emits only `new`/`inc`/`dec`/`gone`; `sale7` and
`resync` are classifications added by the cycle layer (R25, R24). -/
inductive EventKind where
  | new
  | inc
  | dec
  | gone
  | sale7
  | resync
deriving DecidableEq, Repr

/--
Per-key diff classification (`poller/diff.py: diff_sessions`).
`none` means the key was absent from the previous snapshot, so any current
count is a `new` event with `before = 0`. An unchanged count emits nothing,
which is the first line of the no-duplicate guarantee: a steady snapshot
produces no events and therefore no notifications.
-/
def classify : Option Nat → Nat → Option EventKind
  | none, _ => some .new
  | some before, after =>
      if after > before then some .inc
      else if after < before then some .dec
      else none

theorem classify_new (after : Nat) : classify none after = some .new := rfl

theorem classify_unchanged (n : Nat) : classify (some n) n = none := by
  simp [classify]

theorem classify_inc {before after : Nat} (h : after > before) :
    classify (some before) after = some .inc := by
  simp [classify, h]

theorem classify_dec {before after : Nat} (h : after < before) :
    classify (some before) after = some .dec := by
  have hnot : ¬ after > before := by omega
  simp [classify, h, hnot]

/--
`gone` requires a strictly positive previous count (`diff.py` skips
`before <= 0`), so a zero-count entry in the previous snapshot cannot
produce a spurious removal.
-/
def goneKind (before : Nat) : Option EventKind :=
  if before > 0 then some .gone else none

theorem goneKind_zero : goneKind 0 = none := rfl

theorem goneKind_positive {before : Nat} (h : before > 0) :
    goneKind before = some .gone := by
  simp [goneKind, h]

/--
Only availability appearing wakes a phone (`diff.py: is_alerting`,
`cycle.py: _should_notify`, R43). `dec`/`gone` roll up in the database
only, `sale7` waits for the 08:15 summary, and `resync` is a gap marker.
-/
def shouldNotify : EventKind → Bool
  | .new => true
  | .inc => true
  | _ => false

theorem shouldNotify_new : shouldNotify .new = true := rfl
theorem shouldNotify_inc : shouldNotify .inc = true := rfl
theorem shouldNotify_dec : shouldNotify .dec = false := rfl
theorem shouldNotify_gone : shouldNotify .gone = false := rfl
theorem shouldNotify_sale7 : shouldNotify .sale7 = false := rfl
theorem shouldNotify_resync : shouldNotify .resync = false := rfl

/--
Sale7 re-labelling (R25) touches only `new`/`inc`; every other kind passes
through unchanged. After re-labelling, nothing in the batch is notifiable
in the same round, which is what keeps the 07:00 sale burst silent.
-/
def relabelSale7 : EventKind → EventKind
  | .new => .sale7
  | .inc => .sale7
  | kind => kind

theorem relabelSale7_dec : relabelSale7 .dec = .dec := rfl
theorem relabelSale7_gone : relabelSale7 .gone = .gone := rfl
theorem relabelSale7_resync : relabelSale7 .resync = .resync := rfl

theorem relabelSale7_never_notifies (kind : EventKind) :
    shouldNotify (relabelSale7 kind) = false := by
  cases kind <;> rfl

/--
Dataset isolation (R21): a sport whose fetch or parse failed contributes
no events at all, in particular no `gone` events for its stored sessions,
while the remaining datasets diff normally.
-/
def sportEvents (ok : Bool) (events : List EventKind) : List EventKind :=
  if ok then events else []

theorem failed_sport_emits_nothing (events : List EventKind) :
    sportEvents false events = [] := rfl

theorem ok_sport_keeps_events (events : List EventKind) :
    sportEvents true events = events := rfl

/--
WAF latch backoff ladder (`poller/gate.py: LATCH_LADDER`), indexed by the
number of recorded latches and capped at the last rung. The gate raises
instead of sleeping inline, so the caller waits without blocking the gate
(R15); the cap bounds any single wait at 300 seconds.
-/
def latchBackoff (latchCount : Nat) : Nat :=
  if latchCount ≤ 1 then 90
  else if latchCount = 2 then 150
  else if latchCount = 3 then 240
  else 300

theorem latchBackoff_first : latchBackoff 1 = 90 := rfl
theorem latchBackoff_second : latchBackoff 2 = 150 := rfl
theorem latchBackoff_third : latchBackoff 3 = 240 := rfl
theorem latchBackoff_capped : latchBackoff 4 = 300 := rfl
theorem latchBackoff_stays_capped : latchBackoff 10 = 300 := rfl

theorem latchBackoff_le_cap (latchCount : Nat) :
    latchBackoff latchCount ≤ 300 := by
  unfold latchBackoff
  by_cases h1 : latchCount ≤ 1 <;> by_cases h2 : latchCount = 2 <;>
    by_cases h3 : latchCount = 3 <;> simp [h1, h2, h3]

/--
Safe mode (`poller/gate.py`): three latches within the 30-minute window
enter safe mode for one hour, and the cycle cadence doubles from 60 to
120 seconds while it lasts.
-/
def safeMode (recentLatches : Nat) : Bool := decide (3 ≤ recentLatches)

theorem safeMode_at_three : safeMode 3 = true := rfl
theorem safeMode_below_three : safeMode 2 = false := rfl

def targetCycleSeconds (safe : Bool) : Nat := if safe then 120 else 60

theorem targetCycleSeconds_doubled :
    targetCycleSeconds true = 2 * targetCycleSeconds false := rfl

/-- A reserved block of sequence numbers, inclusive at both ends. -/
structure SeqBlock where
  first : Nat
  last : Nat

/--
Block allocation (`poller/seq.py: SeqAllocator.allocate`): reserving `n`
numbers from counter `c` hands out `c + 1` first and leaves the counter at
`c + n`. Consecutive blocks therefore never overlap, which is the
no-duplicate guarantee for event sequence numbers; a gap is safe, a
duplicate is not.
-/
def allocateBlock (counter n : Nat) : SeqBlock :=
  { first := counter + 1, last := counter + n }

theorem allocateBlock_first (counter n : Nat) :
    (allocateBlock counter n).first = counter + 1 := rfl

theorem allocateBlock_last (counter n : Nat) :
    (allocateBlock counter n).last = counter + n := rfl

theorem allocateBlock_no_overlap (counter n m : Nat) :
    (allocateBlock counter n).last < (allocateBlock (counter + n) m).first := by
  show counter + n < counter + n + 1
  omega

/--
The counter never moves backwards (`poller/seq.py: reserve`): the new
counter is built from the maximum of the authoritative R2 value and the
local cache, so a cache that ran ahead during an outage cannot cause a
number to be handed out twice.
-/
def reserveCounter (r2 local n : Nat) : Nat := max r2 local + n

theorem reserveCounter_ge_r2 (r2 local n : Nat) :
    r2 ≤ reserveCounter r2 local n := by
  unfold reserveCounter
  omega

theorem reserveCounter_ge_local (r2 local n : Nat) :
    local ≤ reserveCounter r2 local n := by
  unfold reserveCounter
  omega

/--
Degraded allocation (`poller/seq.py: _allocate_local`): when the Worker
route is unreachable the allocator skips a 1000-number block before handing
out numbers, so numbers the authority may already have issued are never
reused. In local-only mode (R58, empty `SEQ_URL`) there is no authority and
no skip; allocation is plain sequential from the local file.
-/
def fallbackBuffer : Nat := 1000

def fallbackFirst (local : Nat) : Nat := local + fallbackBuffer + 1

theorem fallbackFirst_skips_block (local : Nat) :
    fallbackFirst local = local + 1001 := rfl

theorem fallbackFirst_ahead (local : Nat) : local < fallbackFirst local := by
  unfold fallbackFirst fallbackBuffer
  omega

/--
Cycle phases (`poller/cycle.py: run_cycle`). A WAF latch during the fetch
phase aborts the round before any session or event write, so a partial
snapshot is never persisted (R15). Persistence itself is a single SQLite
transaction covering session upserts, deletes and the events that explain
them, and sequence numbers are reserved before that transaction opens, so
an allocator failure cannot leave sessions updated without their events.
-/
inductive Phase where
  | fetch
  | diff
  | allocate
  | persist
  | notify
  | done
  | aborted
deriving DecidableEq, Repr

/-- Phase transition; the Boolean is "the gate raised a WAF latch". -/
def nextPhase : Phase → Bool → Phase
  | .fetch, true => .aborted
  | .fetch, false => .diff
  | .diff, _ => .allocate
  | .allocate, _ => .persist
  | .persist, _ => .notify
  | .notify, _ => .done
  | .done, _ => .done
  | .aborted, _ => .aborted

theorem fetch_latch_aborts : nextPhase .fetch true = .aborted := rfl
theorem fetch_ok_diffs : nextPhase .fetch false = .diff := rfl

theorem aborted_terminal (latch : Bool) :
    nextPhase .aborted latch = .aborted := by
  cases latch <;> rfl

theorem done_terminal (latch : Bool) :
    nextPhase .done latch = .done := by
  cases latch <;> rfl

/--
A full successful round walks fetch, diff, allocate, persist, notify and
ends done; notification bookkeeping then marks exactly the sequence
numbers a channel accepted, and only for `new`/`inc` (R37), which the
`shouldNotify` table above fixes.
-/
theorem successful_round :
    nextPhase (nextPhase (nextPhase (nextPhase (nextPhase .fetch false)
      false) false) false) false = .done := rfl

end PlayFinder
