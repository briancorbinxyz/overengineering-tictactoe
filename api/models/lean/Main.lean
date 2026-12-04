import TicTacToe
import Lean.Data.Json

/-!
The model, as a program proptastic starts: it speaks proptastic's model protocol. Its first line
names the model, its outcomes and its theorems; then, for each line in, one position, it says
which outcome that is and what the code should answer: the position's status and the result of
perfect play from it.
-/

open Lean (Json)
open TicTacToe

def outcomes : List (String × String) :=
  [("x-wins", "X has three in a row"),
   ("o-wins", "O has three in a row"),
   ("draw", "the board is full, or no line is left that one player could fill"),
   ("ongoing", "the game is still in play")]

def proved : List Lean.Name :=
  [``TicTacToe.eight_lines, ``TicTacToe.lines_on_the_board, ``TicTacToe.empty_is_ongoing]

def label : Status → String
  | .xWins => "x-wins"
  | .oWins => "o-wins"
  | .draw => "draw"
  | .ongoing => "ongoing"

def result (v : Int) : String :=
  if v > 0 then "x" else if v < 0 then "o" else "draw"

/-- A board from its cells, row by row: X, O, or _ for empty. -/
def board (cells : String) : Except String Board :=
  if cells.length != 9 then .error s!"nine cells expected, got {cells.length}"
  else cells.toList.mapM fun
    | 'X' => .ok (some .x)
    | 'O' => .ok (some .o)
    | '_' => .ok none
    | c => .error s!"unexpected cell {c}"

def answer (line : String) : Except String Json := do
  let position ← (← Json.parse line).getArrVal? 0
  let b ← board (← position.getObjValAs? String "cells")
  let s := status b
  return Json.mkObj
    [("outcome", label s),
     ("answer", Json.mkObj [("status", label s), ("perfect", result (value b))])]

def hello : Json :=
  Json.mkObj
    [("model", "TicTacToe"),
     ("outcomes", Json.arr (outcomes.toArray.map fun (name, about) =>
        Json.mkObj [("name", name), ("about", about)])),
     ("proved", Json.arr (proved.toArray.map fun name => Json.str name.toString))]

partial def serve (stdin stdout : IO.FS.Stream) : IO Unit := do
  let line ← stdin.getLine
  if line.isEmpty then return
  let reply := match answer line with
    | .ok json => json
    | .error message => Json.mkObj [("error", Json.str message)]
  stdout.putStrLn reply.compress
  stdout.flush
  serve stdin stdout

def main : IO Unit := do
  let stdout ← IO.getStdout
  stdout.putStrLn hello.compress
  stdout.flush
  serve (← IO.getStdin) stdout
