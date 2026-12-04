/-!
# Tic-tac-toe on 3×3, three in a row

The rules, written to be read: a board is nine cells, row by row; X moves first; a player wins
with three of their marks along one of the eight lines; play ends at a win, a full board, or
when no line is left that one player alone could still fill (a draw). Then the game's value
under perfect play, by plain minimax over every line of play.
-/

namespace TicTacToe

inductive Player where
  | x
  | o
  deriving Repr, DecidableEq, Inhabited

abbrev Cell := Option Player

/-- Nine cells, row by row. -/
abbrev Board := List Cell

/-- The eight lines: three rows, three columns, two diagonals. -/
def lines : List (List Nat) :=
  [[0, 1, 2], [3, 4, 5], [6, 7, 8],
   [0, 3, 6], [1, 4, 7], [2, 5, 8],
   [0, 4, 8], [2, 4, 6]]

def cell (b : Board) (i : Nat) : Cell := (b.getD i none)

def count (b : Board) (p : Player) : Nat := (b.filter (· == some p)).length

/-- Whose move it is: X when the counts are level. -/
def toMove (b : Board) : Player :=
  if count b .x == count b .o then .x else .o

def wins (b : Board) (p : Player) : Bool :=
  lines.any fun l => l.all fun i => cell b i == some p

def empties (b : Board) : List Nat :=
  (List.range 9).filter fun i => cell b i == none

/-- A line one player alone could still fill: it holds no marks of both. -/
def open_ (b : Board) (l : List Nat) : Bool :=
  !(l.any (fun i => cell b i == some .x) && l.any (fun i => cell b i == some .o))

inductive Status where
  | xWins
  | oWins
  | draw
  | ongoing
  deriving Repr, DecidableEq

def status (b : Board) : Status :=
  if wins b .x then .xWins
  else if wins b .o then .oWins
  else if (empties b).isEmpty || !(lines.any (open_ b)) then .draw
  else .ongoing

def place (b : Board) (i : Nat) (p : Player) : Board := b.set i (some p)

/-- The game's value under perfect play: 1 when X wins, -1 when O wins, 0 for a draw. -/
partial def value (b : Board) : Int :=
  match status b with
  | .xWins => 1
  | .oWins => -1
  | .draw => 0
  | .ongoing =>
    let p := toMove b
    let values := (empties b).map fun i => value (place b i p)
    match p with
    | .x => values.foldl max (-1)
    | .o => values.foldl min 1

def empty : Board := List.replicate 9 none

/-- There are eight lines. -/
theorem eight_lines : lines.length = 8 := by decide

/-- Every line is three cells of the board. -/
theorem lines_on_the_board : ∀ l ∈ lines, l.length = 3 ∧ ∀ i ∈ l, i < 9 := by decide

/-- The empty board is still in play. -/
theorem empty_is_ongoing : status empty = .ongoing := by decide

end TicTacToe
