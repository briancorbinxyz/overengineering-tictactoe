------------------------------- MODULE Session -------------------------------
\* version: 1
\* A game client's session with the server, as the client sees it. The server
\* assigns the client its marker (Start), then sends a state each time it is
\* the client's move (NextMove), which the client answers with a move, and ends
\* the game with the exit code (Exit). The server can also send what isn't a
\* message (Garbage), or hang up (HangUp). A session that hasn't started can't
\* take a state, an exit or a hang-up; one that has can't be started again.
EXTENDS Naturals

CONSTANT MaxMoves

VARIABLES phase, moves

vars == <<phase, moves>>

Phases == {"connected", "playing", "done", "failed"}

TypeOK == phase \in Phases /\ moves \in 0..MaxMoves

Init == phase = "connected" /\ moves = 0

Start ==
  \/ phase = "connected" /\ phase' = "playing" /\ UNCHANGED moves
  \/ phase = "playing" /\ phase' = "failed" /\ UNCHANGED moves

NextMove ==
  \/ phase = "playing" /\ moves < MaxMoves /\ moves' = moves + 1 /\ UNCHANGED phase
  \/ phase = "connected" /\ phase' = "failed" /\ UNCHANGED moves

Exit ==
  \/ phase = "playing" /\ phase' = "done" /\ UNCHANGED moves
  \/ phase = "connected" /\ phase' = "failed" /\ UNCHANGED moves

Garbage ==
  phase \in {"connected", "playing"} /\ phase' = "failed" /\ UNCHANGED moves

HangUp ==
  \/ phase = "playing" /\ phase' = "done" /\ UNCHANGED moves
  \/ phase = "connected" /\ phase' = "failed" /\ UNCHANGED moves

Next == Start \/ NextMove \/ Exit \/ Garbage \/ HangUp

Spec == Init /\ [][Next]_vars

\* Only a session in play has answered states.
MovesOnlyInPlay == phase = "connected" => moves = 0
==============================================================================
