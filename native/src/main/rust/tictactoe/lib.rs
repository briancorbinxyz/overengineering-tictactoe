use std::{
    ffi::{c_char, c_int, CString},
    slice,
};

/// ----------------------------------------------------------------------------
/// # TicTacToe Library FFI bindings
/// ----------------------------------------------------------------------------

/// Writes the current package version as a null-terminated C-style string to the provided buffer.
///
/// # Arguments
/// * `buffer` - A mutable pointer to a buffer that will receive the version string.
/// * `len` - The length of the buffer in bytes.
///
/// # Returns
/// - If `buffer` is `null`, returns the required length of the buffer (including the null terminator).
/// - If the buffer is too small, returns `-1`.
/// - Otherwise, writes the version string to the buffer and returns the length of the version string (including the null terminator).
#[no_mangle]
pub extern "C" fn version(buffer: *mut u8, len: usize) -> isize {
    let version = env!("CARGO_PKG_VERSION");
    let version_bytes = version.as_bytes();
    let required_len = version_bytes.len() + 1; // +1 for null terminator

    if buffer.is_null() {
        return required_len as isize;
    }

    if len < version_bytes.len() {
        return -1;
    }

    unsafe {
        let buffer_slice = slice::from_raw_parts_mut(buffer, required_len);
        buffer_slice[..version_bytes.len()].copy_from_slice(version_bytes);
        buffer_slice[version_bytes.len()] = 0; // null terminator
    }

    required_len as isize
}

type Callback = unsafe extern "C" fn(*const c_char, c_int);

/// Calls the provided callback function with the current package version as a C-style string.
///
/// The callback function will be called with the following arguments:
/// - `*const c_char`: A pointer to a null-terminated C-style string containing the package version.
/// - `c_int`: The length of the version string, including the null terminator.
///
/// This function is marked as `unsafe` because it calls the provided callback function, which may perform unsafe operations.
#[no_mangle]
pub unsafe extern "C" fn version_string(callback: Callback) {
    let version = env!("CARGO_PKG_VERSION");
    let c_string = CString::new(version).expect("CString::new failed");
    callback(c_string.as_ptr(), (version.len() + 1) as c_int);
}

/// ----------------------------------------------------------------------------
/// # TicTacToe GameBoard FFI bindings
/// ----------------------------------------------------------------------------

#[no_mangle]
pub extern "C" fn new_game_board(dimension: u32, chain_length: u32) -> *mut tictactoe::GameBoard {
    Box::into_raw(Box::new(tictactoe::GameBoard::new_with_chain_length(
        dimension,
        chain_length,
    )))
}

#[no_mangle]
pub unsafe extern "C" fn free_game_board(game_board: *mut tictactoe::GameBoard) {
    drop(Box::from_raw(game_board));
}

#[no_mangle]
pub unsafe extern "C" fn get_game_board_dimension(game_board: *mut tictactoe::GameBoard) -> u32 {
    (*game_board).get_dimension()
}

#[no_mangle]
pub unsafe extern "C" fn get_game_board_value_at_index(
    game_board: *mut tictactoe::GameBoard,
    index: u32,
) -> u32 {
    (*game_board).get_with_index(index)
}

#[no_mangle]
pub unsafe extern "C" fn get_game_board_with_value_at_index(
    game_board: *mut tictactoe::GameBoard,
    index: u32,
    value: u32,
) -> *mut tictactoe::GameBoard {
    Box::into_raw(Box::new((*game_board).with_value_at_index(index, value)))
}

#[no_mangle]
pub unsafe extern "C" fn get_game_board_is_full(game_board: *mut tictactoe::GameBoard) -> bool {
    (*game_board).is_full()
}

#[no_mangle]
pub unsafe extern "C" fn get_game_board_has_chain(
    game_board: *mut tictactoe::GameBoard,
    value: u32,
) -> bool {
    (*game_board).has_chain(value)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_ffi_can_manage_game_board_lifecycle_with_raw_pointer() {
        let board_ptr = new_game_board(3, 3);
        assert!(!board_ptr.is_null());
        unsafe {
            free_game_board(board_ptr);
        }
    }

    #[test]
    fn test_ffi_can_get_game_board_value_at_index() {
        let board_ptr = new_game_board(3, 3);
        assert!(!board_ptr.is_null());
        unsafe {
            assert_eq!(get_game_board_value_at_index(board_ptr, 0), 0);
            free_game_board(board_ptr);
        }
    }

    #[test]
    fn test_ffi_can_update_a_gameboard_immutably() {
        let board_ptr = new_game_board(3, 3);
        unsafe {
            let updated_board_ptr = get_game_board_with_value_at_index(board_ptr, 4, 2);
            assert_eq!(get_game_board_value_at_index(board_ptr, 4), 0);
            assert_eq!(get_game_board_value_at_index(updated_board_ptr, 4), 2);
            free_game_board(board_ptr);
            free_game_board(updated_board_ptr);
        }
    }

    #[test]
    fn test_ffi_can_check_empty_game_board_has_available_moves() {
        let board_ptr = new_game_board(3, 3);
        unsafe {
            assert!(!get_game_board_is_full(board_ptr));
            free_game_board(board_ptr);
        }
    }

    #[test]
    fn test_ffi_can_check_full_game_board_has_no_available_moves() {
        let mut board_ptr = new_game_board(3, 3);
        unsafe {
            for i in 0..9 {
                board_ptr = get_game_board_with_value_at_index(board_ptr, i, i % 2 + 1);
            }
            assert!(get_game_board_is_full(board_ptr));
        }
    }

    #[test]
    fn test_ffi_can_check_for_winning_chain() {
        let mut board_ptr = new_game_board(3, 3);
        unsafe {
            for i in 0..3 {
                board_ptr = get_game_board_with_value_at_index(board_ptr, i, 1);
            }
            assert!(get_game_board_has_chain(board_ptr, 1));
            free_game_board(board_ptr);
        }
    }
}

/// ----------------------------------------------------------------------------
/// # TicTacToe
/// ----------------------------------------------------------------------------

mod tictactoe {

    #[derive(Clone)]
    pub struct GameBoard {
        dimension: u32,
        chain_length: u32,
        content: Vec<Vec<u32>>,
    }

    impl GameBoard {
        pub fn new(dimension: u32) -> Self {
            Self::new_with_chain_length(dimension, dimension)
        }

        pub fn new_with_chain_length(dimension: u32, chain_length: u32) -> Self {
            let content = vec![vec![0u32; dimension as usize]; dimension as usize];
            GameBoard {
                dimension,
                chain_length,
                content,
            }
        }

        pub fn get_dimension(&self) -> u32 {
            self.dimension
        }

        pub fn get(&self, row: u32, col: u32) -> u32 {
            self.content[row as usize][col as usize]
        }

        pub fn get_with_index(&self, index: u32) -> u32 {
            let row = index / self.dimension;
            let col = index % self.dimension;
            self.get(row, col)
        }

        pub fn with_value_at(&self, row: u32, col: u32, value: u32) -> Self {
            let mut new_board = self.clone();
            new_board.set(row, col, value);
            new_board
        }

        pub fn with_value_at_index(&self, index: u32, value: u32) -> Self {
            let mut new_board = self.clone();
            new_board.set_with_index(index, value);
            new_board
        }

        pub fn is_empty_at(&self, row: u32, col: u32) -> bool {
            self.get(row, col) == 0
        }

        pub fn is_empty_at_index(&self, index: u32) -> bool {
            self.get_with_index(index) == 0
        }

        fn set(&mut self, row: u32, col: u32, value: u32) {
            self.content[row as usize][col as usize] = value;
        }

        fn set_with_index(&mut self, index: u32, value: u32) {
            let row = index / self.dimension;
            let col = index % self.dimension;
            self.set(row, col, value)
        }

        pub fn is_full(&self) -> bool {
            for row in &self.content {
                for value in row {
                    if *value == 0 {
                        return false;
                    }
                }
            }
            true
        }

        pub fn has_chain(&self, player: u32) -> bool {
            self.has_chain_in_rows(player)
                || self.has_chain_in_cols(player)
                || self.has_chain_in_diagonals(player)
        }

        fn has_chain_in_line(&self, player: u32, positions: &[(u32, u32)]) -> bool {
            let mut chain: u32 = 0;
            for &(r, c) in positions {
                if self.get(r, c) == player {
                    chain += 1;
                    if chain >= self.chain_length {
                        return true;
                    }
                } else {
                    chain = 0;
                }
            }
            false
        }

        fn has_chain_in_rows(&self, player: u32) -> bool {
            for row in 0..self.dimension {
                let positions: Vec<(u32, u32)> =
                    (0..self.dimension).map(|col| (row, col)).collect();
                if self.has_chain_in_line(player, &positions) {
                    return true;
                }
            }
            false
        }

        fn has_chain_in_cols(&self, player: u32) -> bool {
            for col in 0..self.dimension {
                let positions: Vec<(u32, u32)> =
                    (0..self.dimension).map(|row| (row, col)).collect();
                if self.has_chain_in_line(player, &positions) {
                    return true;
                }
            }
            false
        }

        fn has_chain_in_diagonals(&self, player: u32) -> bool {
            let d = self.dimension;
            let cl = self.chain_length;
            // A chain longer than the board, or of no cells, has no diagonal to start on (and
            // `d - cl` and `cl - 1` below would overflow): rows and columns answer for it
            if cl == 0 || cl > d {
                return false;
            }
            // All downward-right diagonals (\)
            for start_row in 0..=(d - cl) {
                for start_col in 0..=(d - cl) {
                    let len = d - std::cmp::max(start_row, start_col);
                    let positions: Vec<(u32, u32)> =
                        (0..len).map(|k| (start_row + k, start_col + k)).collect();
                    if self.has_chain_in_line(player, &positions) {
                        return true;
                    }
                }
            }
            // All downward-left diagonals (/)
            for start_row in 0..=(d - cl) {
                for start_col in (cl - 1)..d {
                    let len = std::cmp::min(d - start_row, start_col + 1);
                    let positions: Vec<(u32, u32)> =
                        (0..len).map(|k| (start_row + k, start_col - k)).collect();
                    if self.has_chain_in_line(player, &positions) {
                        return true;
                    }
                }
            }
            false
        }
    }

    /// Properties of the board, run by proptastic (https://docs.proptastic.io) as plain tests.
    ///
    /// A board is drawn as its dimension and a list of cell values, laid out row by row; cells
    /// past the end of the list stay empty, so a shrunk failure is a small, mostly empty board.
    #[cfg(test)]
    mod properties {
        use super::*;
        use proptastic::{assume, for_all, lists};

        /// The board with these cells, laid out row by row from the top left.
        fn board(dimension: u32, chain_length: u32, cells: &[u32]) -> GameBoard {
            let mut board = GameBoard::new_with_chain_length(dimension, chain_length);
            for (index, &value) in cells
                .iter()
                .take((dimension * dimension) as usize)
                .enumerate()
            {
                board.set_with_index(index as u32, value);
            }
            board
        }

        /// A chain by brute force: from every cell, in each of the four directions, the next
        /// `chain_length` cells are all the player's.
        fn has_chain_by_brute_force(board: &GameBoard, player: u32) -> bool {
            let d = board.dimension as i64;
            let cl = board.chain_length as i64;
            let at = |r: i64, c: i64| (0..d).contains(&r) && (0..d).contains(&c);
            (0..d).any(|r| {
                (0..d).any(|c| {
                    [(0, 1), (1, 0), (1, 1), (1, -1)].iter().any(|&(dr, dc)| {
                        (0..cl).all(|k| {
                            let (rr, cc) = (r + k * dr, c + k * dc);
                            at(rr, cc) && board.get(rr as u32, cc as u32) == player
                        })
                    })
                })
            })
        }

        #[test]
        fn an_index_is_its_row_and_column() {
            for_all((1u32..=7, lists(0u32..=2), 0u32..49))
                .id("native-index-is-row-and-column")
                .check(|(dimension, cells, index)| {
                    assume(index < dimension * dimension);
                    let board = board(dimension, dimension, &cells);
                    assert_eq!(
                        board.get_with_index(index),
                        board.get(index / dimension, index % dimension)
                    );
                    assert_eq!(
                        board.is_empty_at_index(index),
                        board.get_with_index(index) == 0
                    );
                });
        }

        #[test]
        fn a_move_changes_only_its_own_cell_of_a_new_board() {
            for_all((1u32..=7, lists(0u32..=2), 0u32..49, 1u32..=2))
                .id("native-move-changes-one-cell")
                .check(|(dimension, cells, index, value)| {
                    assume(index < dimension * dimension);
                    let before = board(dimension, dimension, &cells);
                    let after = before.with_value_at_index(index, value);
                    for i in 0..dimension * dimension {
                        let expected = if i == index {
                            value
                        } else {
                            before.get_with_index(i)
                        };
                        assert_eq!(after.get_with_index(i), expected, "cell {i}");
                    }
                    assert_eq!(
                        before.get_with_index(index),
                        board(dimension, dimension, &cells).get_with_index(index),
                        "the board moved from is unchanged"
                    );
                });
        }

        #[test]
        fn a_board_is_full_when_no_cell_is_empty() {
            for_all((0u32..=7, lists(0u32..=2)))
                .id("native-full-when-none-empty")
                .check(|(dimension, cells)| {
                    let board = board(dimension, dimension, &cells);
                    let empty = (0..dimension * dimension).any(|i| board.is_empty_at_index(i));
                    assert_eq!(board.is_full(), !empty);
                });
        }

        /// Every valid board: a chain length from 1 to the dimension, as the Java side allows.
        #[test]
        fn a_chain_is_found_where_brute_force_finds_one() {
            for_all((1u32..=6, 1u32..=6, lists(0u32..=2), 1u32..=2))
                .id("native-chain-matches-brute-force")
                .check(|(dimension, chain_length, cells, player)| {
                    assume(chain_length <= dimension);
                    let board = board(dimension, chain_length, &cells);
                    assert_eq!(
                        board.has_chain(player),
                        has_chain_by_brute_force(&board, player)
                    );
                });
        }

        /// Random boards are sparse, so a chain in one direction alone is rare in them: here one
        /// is laid on purpose, from any cell it fits from, in each of the four directions. The
        /// draws are folded into what fits (a chain no longer than the board, a start that leaves
        /// room for it), so none is thrown away.
        #[test]
        fn a_chain_laid_in_any_direction_is_found() {
            const DIRECTIONS: [(i64, i64); 4] = [(0, 1), (1, 0), (1, 1), (1, -1)];
            for_all((1u32..=6, 0u32..6, 0u32..6, 0u32..6, 0usize..4, 1u32..=2))
                .id("native-laid-chain-is-found")
                .check(|(dimension, length, row, col, direction, player)| {
                    let (dr, dc) = DIRECTIONS[direction];
                    let chain_length = 1 + length % dimension;
                    let room = dimension - chain_length + 1;
                    // Where a chain may start along an axis it moves on: forward, from the first
                    // `room` places; backward, from the last `room`; still, from anywhere
                    let start = |drawn: u32, step: i64| match step {
                        1 => drawn % room,
                        -1 => chain_length - 1 + drawn % room,
                        _ => drawn % dimension,
                    };
                    let (row, col) = (start(row, dr) as i64, start(col, dc) as i64);
                    let mut board = GameBoard::new_with_chain_length(dimension, chain_length);
                    for k in 0..chain_length as i64 {
                        board.set((row + k * dr) as u32, (col + k * dc) as u32, player);
                    }
                    assert!(board.has_chain(player), "the chain laid is found");
                    assert!(!board.has_chain(3 - player), "the other player has none");
                });
        }

        /// The crate is published for any FFI caller, not only the Java one that checks its
        /// arguments: a chain length the board can't hold, or none, is answered, not a panic.
        #[test]
        fn any_chain_length_is_answered() {
            for_all((0u32..=6, 0u32..=9, lists(0u32..=2), 1u32..=2))
                .id("native-any-chain-length-answered")
                // Overflowed in the diagonal scan before it had a guard
                .example((0, 0, vec![], 1))
                .check(|(dimension, chain_length, cells, player)| {
                    let board = board(dimension, chain_length, &cells);
                    if chain_length > dimension {
                        assert!(!board.has_chain(player), "no room for the chain");
                    } else {
                        board.has_chain(player);
                    }
                });
        }
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        #[test]
        fn test_new_game_board_creation() {
            let board = GameBoard::new(3);
            assert_eq!(board.dimension, 3);
            assert_eq!(board.content.len(), 3);
            for row in board.content {
                assert_eq!(row.len(), 3);
                for cell in row {
                    assert_eq!(cell, 0);
                }
            }
        }

        #[test]
        fn test_new_game_board_empty() {
            let board = GameBoard::new(0);
            assert_eq!(board.dimension, 0);
            assert!(board.content.is_empty());
        }

        #[test]
        fn test_new_game_board_large() {
            let dimension = 100;
            let board = GameBoard::new(dimension);
            assert_eq!(board.dimension, dimension);
            assert_eq!(board.content.len(), dimension as usize);
            for row in board.content {
                assert_eq!(row.len(), dimension as usize);
                for cell in row {
                    assert_eq!(cell, 0);
                }
            }
        }

        #[test]
        fn test_set_and_retrieve_with_index() {
            let mut board = GameBoard::new(3);
            board.set_with_index(0, 99);
            assert_eq!(board.get_with_index(0), 99);
        }

        #[test]
        fn test_immutably_set_with_index() {
            let board = GameBoard::new(3);
            let new_board = board.with_value_at_index(0, 99);
            assert_eq!(board.get_with_index(0), 0);
            assert_eq!(new_board.get_with_index(0), 99);
        }

        #[test]
        fn test_can_check_for_empty() {
            let board = GameBoard::new(1);
            assert_eq!(board.is_empty_at(0, 0), true);
            assert_eq!(board.is_empty_at_index(0), true);
        }

        #[test]
        fn test_can_check_for_full() {
            let mut board = GameBoard::new(1);
            board.set(0, 0, 1);
            assert_eq!(board.is_full(), true);
        }

        #[test]
        fn test_empty_board_has_no_chain() {
            let board = GameBoard::new(3);
            assert_eq!(board.has_chain(1), false);
        }

        #[test]
        fn test_can_detect_winning_row_chain() {
            let mut board = GameBoard::new(3);
            for r in 0..3 {
                board.set(r, 0, 1);
            }
            assert_eq!(board.has_chain(1), true);
        }

        #[test]
        fn test_can_detect_winning_column_chain() {
            let mut board = GameBoard::new(3);
            for c in 0..3 {
                board.set(1, c, 1);
            }
            assert_eq!(board.has_chain(1), true);
        }

        #[test]
        fn test_can_detect_diagonal_winning_column_chain() {
            let mut board = GameBoard::new(3);
            for o in 0..3 {
                board.set(o, o, 1);
            }
            assert_eq!(board.has_chain(1), true);
        }
    }
}
