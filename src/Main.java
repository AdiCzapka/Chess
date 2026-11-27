import Board.*;
import java.util.*;
import java.io.*;
import Pieces.*;
import GameState.*;
import MachineLearning.*;
import GUI.*;
import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.concurrent.*;
import Tree.*;

public class Main {

    public static Integer counter = 0;
    static long nodesSearched = 0;
    static final double MATE_SCORE = 100000;

    private static final ExecutorService threadPool = Executors.newFixedThreadPool(
        Runtime.getRuntime().availableProcessors(),
        r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });

    public static void main(String[] args) throws InterruptedException {
        PlayingModel model = new PlayingModel(10, 10, 10, 10, 10, 10, 10, 10);
        CompareSearches(4, model);
    }


    public static void StartPregame() throws InterruptedException {
        BlockingQueue<GUISignal> blockingQueue = new LinkedBlockingQueue<>();
        GUI gui = new GUI(blockingQueue);
        Board board = new Board();
        gui.initialiseGUI(board);
        boolean finished = false;
        while (!finished) {
            //
            blockingQueue.clear();
            board = new Board();
            gui.restartGUI(board);
            //Set up gamestate
            String enPassantSquareString = null;
            ArrayList<String> whitePieces = new ArrayList<>();
            whitePieces.add("a1"); whitePieces.add("b1"); whitePieces.add("c1"); whitePieces.add("d1"); whitePieces.add("e1"); whitePieces.add("f1"); whitePieces.add("g1"); whitePieces.add("h1");
            whitePieces.add("a2"); whitePieces.add("b2"); whitePieces.add("c2"); whitePieces.add("d2"); whitePieces.add("e2"); whitePieces.add("f2"); whitePieces.add("g2"); whitePieces.add("h2");
            ArrayList<String> blackPieces = new ArrayList<>();
            blackPieces.add("a7"); blackPieces.add("b7"); blackPieces.add("c7"); blackPieces.add("d7"); blackPieces.add("e7"); blackPieces.add("f7"); blackPieces.add("g7"); blackPieces.add("h7");
            blackPieces.add("a8"); blackPieces.add("b8"); blackPieces.add("c8"); blackPieces.add("d8"); blackPieces.add("e8"); blackPieces.add("f8"); blackPieces.add("g8"); blackPieces.add("h8");
            boolean a1Castling = true;
            boolean h1Castling = true;
            boolean a8Castling = true;
            boolean h8Castling = true;
            int moveCount100 = 0;
            ArrayList<Hash> hashTable = new ArrayList<>();
            StringBuilder gameNotation = new StringBuilder();
            int turnCounter = 0;
            boolean playerIsWhite = false;
            boolean valid = false;
            boolean pressedReplayAtColourSelection = false;
            while (!valid) {
                String userChoice = gui.getColourOption();
                if (userChoice.equals("White")) {
                    playerIsWhite = true;
                    valid = true;
                    if (!gui.getWhitePerspective()){
                        gui.setWhitePerspective(!gui.getWhitePerspective()) ;
                        gui.changeWhiteDown();
                        gui.addButtonsToBoardPanel();
                    }
                }
                else if (userChoice.equals("Black")) {
                    playerIsWhite = false;
                    valid = true;
                    if (gui.getWhitePerspective()){
                        gui.setWhitePerspective(!gui.getWhitePerspective()) ;
                        gui.changeWhiteDown();
                        gui.addButtonsToBoardPanel();
                    }
                }
                else if (userChoice.equals("x")) {
                    pressedReplayAtColourSelection = true;
                    break;
                }
            }
            GameState gameState = new GameState(board, playerIsWhite, enPassantSquareString, whitePieces, blackPieces, a1Castling, h1Castling, a8Castling, h8Castling, moveCount100, hashTable, gameNotation, turnCounter, true);
            SelfHashPosition(gameState);
            if (!pressedReplayAtColourSelection) {
                gameState = PlayGame(gameState, gui);
                if (gameState.getTurnCounter() != -1) {
                    //Wait for replay click
                    gui.getRestartSignal();
                }
            }
        }
    }
    public static GameState PlayGame(GameState gameState, GUI gui) throws InterruptedException {
        PlayingModel bestModel = new PlayingModel(1000, 1000, 1000, 1000, 1000, 1000, 1000, 1000);
        bestModel = InitiateModel(bestModel, true);
        while (true) {
            if (gameState.getWhiteMove()){
                if (gameState.getPlayerIsWhite()) {
                    gameState = PlayerMoveImproved(gameState, gui);
                    if (gameState.getTurnCounter() == -1) {
                        //Reset the game
                        return gameState;
                    }
                }
                else { gameState = ModelMoveImproved(gameState, bestModel, gui); }
            }
            else {
                if (!gameState.getPlayerIsWhite()) {
                    gameState = PlayerMoveImproved(gameState, gui);
                    if (gameState.getTurnCounter() == -1) {
                        //Reset the game
                        return gameState;
                    }
                }
                else { gameState = ModelMoveImproved(gameState, bestModel, gui); }
            }
            //After move, check for draw / checkmate
            if (gameState.getWhiteWin()) {
                System.out.println("White wins");
                System.out.println(gameState.getGameNotation());
                return gameState;
            } else if (gameState.getBlackWin()) {
                System.out.println("Black wins!");
                System.out.println(gameState.getGameNotation());
                return gameState;
            } else if (gameState.getStalemate()) {
                System.out.println("Stalemate!");
                System.out.println(gameState.getGameNotation());
                return gameState;
            } else if (gameState.getMoveRule50()) {
                System.out.println("Draw by 50 move rule!");
                System.out.println(gameState.getGameNotation());
                return gameState;
            } else if (gameState.getRepetitionDraw()) {
                System.out.println("Draw by repetition!");
                System.out.println(gameState.getGameNotation());
                return gameState;
            }
        }
    }
    public static GameState PlayerMoveImproved(GameState gameState, GUI gui) throws InterruptedException {
        //Increment turn counter
        gameState.setTurnCounter(gameState.getTurnCounter() + 1);
        //Repeatedly ask player to pick a piece to move, and where to move it to
        do {
            gameState = PlayerPicksPieceNew(gameState, gui);
            if (gameState.getTurnCounter() == -1) {
                return gameState;
            }
            gameState =  PlayerPicksMoveNew(gameState, gui);
            if (gameState.getTurnCounter() == -1) {
                return gameState;
            }
            //Add clearing the red squares in here
            gui.removeAttackSquares(gameState.getBoard());
        } while (gameState.getDestinationSquareString() == null);
        //Check for castling
        if (gameState.getDestinationSquareString().equals("O-O-O") || gameState.getDestinationSquareString().equals("O-O")) {
            //Castling requires different logic to normal moves.
            //Make move on board. This also updates the piece lists, and handles castling rights
            HandleCastling(gameState);
            //Update enPassantSquare
            gameState.setEnPassantSquareString(null);
            //Update captureMade
            gameState.setCaptureMade(false);
        }
        else {
            //Update piece Lists
            gameState = UpdatePieceListOuter(gameState);
            //Make move on the board
            gameState = UpdateBoard(gameState);
            //Update EnPassantSquareString
            gameState = UpdateEnPassantSquareString(gameState);
            //Update castling rights
            gameState = UpdateCastlingRights(gameState);
            //Handle promotion
            gameState = HandlePlayerPromotion(gameState, gui);
            if (gameState.getTurnCounter() == -1) {
                return gameState;
            }
        }
        //Add to notation
        gameState = AddToNotation(gameState);
        //50 move rule
        gameState = Check50MoveRule(gameState);
        //3 fold repetition
        gameState = SelfHashPosition(gameState);
        //Check opponent has legal moves
        gameState = CheckOpponentMoves(gameState);
        //Update last variable
        gameState.setWhiteMove(!gameState.getWhiteMove());
        //Update the window
        gui.updatePiecesGUI(CopyBoard(gameState.getBoard()));
        return gameState;
    }
    public static GameState ComputerMoveImproved(GameState gameState) {
        //Increment turn counter
        gameState.setTurnCounter(gameState.getTurnCounter() + 1);
        //Computer makes random moves
        gameState = ComputerPicksMove(gameState);
        //Check for castling
        if (gameState.getDestinationSquareString().equals("O-O-O") || gameState.getDestinationSquareString().equals("O-O")) {
            //Castling requires different logic to normal moves.
            //Make move on board. This also updates the piece lists, and handles castling rights
            HandleCastling(gameState);
            //Update enPassantSquare
            gameState.setEnPassantSquareString(null);
            //Update captureMade
            gameState.setCaptureMade(false);
        }
        else {
            //Update piece Lists
            gameState = UpdatePieceListOuter(gameState);
            //Make move on the board
            gameState = UpdateBoard(gameState);
            //Update EnPassantSquareString
            gameState = UpdateEnPassantSquareString(gameState);
            //Update castling rights
            gameState = UpdateCastlingRights(gameState);
            //Handle promotion
            gameState = HandleComputerPromotion(gameState);

        }
        //Add to notation
        gameState = AddToNotation(gameState);
        //50 move rule
        gameState = Check50MoveRule(gameState);
        //3 fold repetition
        gameState = SelfHashPosition(gameState);
        //Check opponent has legal moves
        gameState = CheckOpponentMoves(gameState);
        //Update last variable
        gameState.setWhiteMove(!gameState.getWhiteMove());
        return gameState;
    }
    public static GameState ModelMoveImproved(GameState gameState, PlayingModel model, GUI gui) {
        //Increment turn counter
        gameState.setTurnCounter(gameState.getTurnCounter() + 1);
        //Computer makes random moves
        gameState = ModelPicksMoveWithMultiThreading(gameState, model);
        //Check for castling
        if (gameState.getDestinationSquareString().equals("O-O-O") || gameState.getDestinationSquareString().equals("O-O")) {
            //Castling requires different logic to normal moves.
            //Make move on board. This also updates the piece lists, and handles castling rights
            HandleCastling(gameState);
            //Update enPassantSquare
            gameState.setEnPassantSquareString(null);
            //Update captureMade
            gameState.setCaptureMade(false);
        }
        else {
            //Update piece Lists
            gameState = UpdatePieceListOuter(gameState);
            //Make move on the board
            gameState = UpdateBoard(gameState);
            //Update EnPassantSquareString
            gameState = UpdateEnPassantSquareString(gameState);
            //Update castling rights
            gameState = UpdateCastlingRights(gameState);
            //Handle promotion
            gameState = HandleModelPromotion(gameState);

        }
        //Add to notation
        gameState = AddToNotation(gameState);
        //50 move rule
        gameState = Check50MoveRule(gameState);
        //3 fold repetition
        gameState = SelfHashPosition(gameState);
        //Check opponent has legal moves
        gameState = CheckOpponentMoves(gameState);
        //Update last variable
        gameState.setWhiteMove(!gameState.getWhiteMove());
        //Update the window
        gui.updatePiecesGUI(CopyBoard(gameState.getBoard()));
        return gameState;
    }
    public static GameState ModelMoveImprovedNoGUI(GameState gameState, PlayingModel model) {
        //Increment turn counter
        gameState.setTurnCounter(gameState.getTurnCounter() + 1);
        //Computer makes random moves
        gameState = ModelPicksMoveWithMultiThreading(gameState, model);
        //Check for castling
        if (gameState.getDestinationSquareString().equals("O-O-O") || gameState.getDestinationSquareString().equals("O-O")) {
            //Castling requires different logic to normal moves.
            //Make move on board. This also updates the piece lists, and handles castling rights
            HandleCastling(gameState);
            //Update enPassantSquare
            gameState.setEnPassantSquareString(null);
            //Update captureMade
            gameState.setCaptureMade(false);
        }
        else {
            //Update piece Lists
            gameState = UpdatePieceListOuter(gameState);
            //Make move on the board
            gameState = UpdateBoard(gameState);
            //Update EnPassantSquareString
            gameState = UpdateEnPassantSquareString(gameState);
            //Update castling rights
            gameState = UpdateCastlingRights(gameState);
            //Handle promotion
            gameState = HandleModelPromotion(gameState);

        }
        //Add to notation
        gameState = AddToNotation(gameState);
        //50 move rule
        gameState = Check50MoveRule(gameState);
        //3 fold repetition
        gameState = SelfHashPosition(gameState);
        //Check opponent has legal moves
        gameState = CheckOpponentMoves(gameState);
        //Update last variable
        gameState.setWhiteMove(!gameState.getWhiteMove());
        return gameState;
    }
    public static ArrayList<String> KingMove(Board board, Square toBeMoved, ArrayList<String> whitePieces, ArrayList<String> blackPieces, boolean a1Castling, boolean h1Castling, boolean a8Castling, boolean h8Castling) {

        //Get all the theoretical moves that the king can make
        ArrayList<String> PseudoMoves = KingAttacks(board, SquareToString(toBeMoved));
        ArrayList<String> finalMoves = new ArrayList<>();
        boolean pieceIsWhite = (Character.isUpperCase(board.getPiece(toBeMoved.getRow(), toBeMoved.getCol())));
        //For each one, check if it leads to the king being in check
        //Simulate the move
        Board tempBoard;
        for (String move : PseudoMoves) {
            //Create copy of board to pass into function
            tempBoard = CopyBoard(board);
            Square moveSquare = StringToSquare(move);
            ArrayList<String> newBlackPieces = new ArrayList<>();
            ArrayList<String> newWhitePieces = new ArrayList<>();
            //Do move on temporary board
            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
            if (pieceIsWhite) tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'K');
            else tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'k');
            //Create list of updated white pieces/ black pieces. It should be the same, but include the moved piece
            if (pieceIsWhite) {
                newWhitePieces = CreateNewPieceList(tempBoard, whitePieces, moveSquare);
                newBlackPieces.addAll(blackPieces);
            }
            else {
                newBlackPieces = CreateNewPieceList(tempBoard, blackPieces, moveSquare);
                newWhitePieces.addAll(whitePieces);
            }
            boolean isCheck = CheckIfCheck(tempBoard, newWhitePieces, newBlackPieces, moveSquare);
            if (!isCheck) finalMoves.add(move);

        }
        //Onto castling (uh oh)
        ArrayList<String> CastlingMoves = CastlingCheck(board, whitePieces, blackPieces, toBeMoved, a1Castling, h1Castling, a8Castling, h8Castling);
        //Once we have the castling legal moves, add them to the king move list
        finalMoves.addAll(CastlingMoves);
        return finalMoves;
    }
    public static ArrayList<String> PawnMove(Board board, Square toBeMoved, ArrayList<String> whitePieces, ArrayList<String> blackPieces, String enPassantSquare) {

        ArrayList<String> PseudoMoves = new ArrayList<>();
        ArrayList<String> finalMoves = new ArrayList<>();
        Board tempBoard;
        boolean pieceIsWhite = false;
        //Figure out if piece is white or black
        if(Character.isUpperCase(board.getPiece(toBeMoved.getRow(), toBeMoved.getCol()))) pieceIsWhite = true;
        //White pieces move up, black pieces go down
        int offset = 1;
        if (!pieceIsWhite) {offset = -1;}
        //Pawns can move up 1, 2 if on the 2nd row or 7th, not if obstructed, and capture diagonally 1

        //Check space above/below is clear
        if (board.getPiece(toBeMoved.getRow() + offset, toBeMoved.getCol()) == '.') {
            PseudoMoves.add(CoordinateToString(toBeMoved.getRow() + offset, toBeMoved.getCol()));
            //Additional check for possible 2nd row double move
            if (pieceIsWhite) {
                if (toBeMoved.getRow() == 1 && board.getPiece(toBeMoved.getRow() + offset * 2, toBeMoved.getCol()) == '.') PseudoMoves.add(CoordinateToString(toBeMoved.getRow() + offset * 2, toBeMoved.getCol()));
            }
            else {
                if (toBeMoved.getRow() == 6 && board.getPiece(toBeMoved.getRow() + offset*2, toBeMoved.getCol()) == '.') PseudoMoves.add(CoordinateToString(toBeMoved.getRow() + offset*2, toBeMoved.getCol()));
            }
        }
        //Captures (Pawn Attacks basically does it, but it returns attacks on empty squares, and before I figure out what I can cut I'll repeat code)

        Integer[][] attackOffsets = new Integer[2][2];
        //Generate moves depending on colour
        if (pieceIsWhite) {attackOffsets[0][0] = 1; attackOffsets[0][1] = -1; attackOffsets[1][0] = 1; attackOffsets[1][1] = 1;}
        else {attackOffsets[0][0] = -1; attackOffsets[0][1] = -1; attackOffsets[1][0] = -1; attackOffsets[1][1] = 1;}
        //Create the attacking squares for each offset
        for (Integer[] attackOffset : attackOffsets) {
            //Get new square coordinates
            int newRow = toBeMoved.getRow() + attackOffset[0];
            int newCol = toBeMoved.getCol() + attackOffset[1];
            //Check square in bounds
            if  (newRow >= 0 && newRow < 8 && newCol >= 0 && newCol < 8) {
                //Check the attacking square is not occupied by friendly piece (not white piece, white piece or black piece, black piece)
                if (!(Character.isUpperCase(board.getPiece(newRow, newCol)) && pieceIsWhite) && !(Character.isLowerCase(board.getPiece(newRow, newCol)) && !pieceIsWhite) && board.getPiece(newRow, newCol) != '.') {
                    //Mismatch colours
                    PseudoMoves.add(CoordinateToString(newRow, newCol));
                }
                //Check for en passant
                if (CoordinateToString(newRow, newCol).equals(enPassantSquare)) PseudoMoves.add(CoordinateToString(newRow, newCol));
            }
        }
        //Now that we have all the possible moves, check if any leave king in check
        for (String move : PseudoMoves) {
            ArrayList<String> newWhitePieces = new ArrayList<>();
            ArrayList<String> newBlackPieces = new ArrayList<>();
            tempBoard = CopyBoard(board);
            Square moveSquare = StringToSquare(move);
            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
            if (move.equals(enPassantSquare)) {
                if (pieceIsWhite) {
                    tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'P');
                    tempBoard.setPiece(moveSquare.getRow() - 1, moveSquare.getCol(), '.');
                }
                else  {
                    tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'p');
                    tempBoard.setPiece(moveSquare.getRow() + 1, moveSquare.getCol(), '.');
                }

            }
            else {
                if (pieceIsWhite) tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'P');
                else tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'p');
            }
            if (pieceIsWhite) {
                newWhitePieces = CreateNewPieceList(tempBoard, whitePieces, moveSquare);
                newBlackPieces.addAll(blackPieces);
            }
            else {
                newBlackPieces = CreateNewPieceList(tempBoard, blackPieces, moveSquare);
                newWhitePieces.addAll(whitePieces);
            }
            boolean IsCheck = CheckIfCheck(tempBoard, newWhitePieces, newBlackPieces, moveSquare);
            if (!IsCheck) finalMoves.add(move);
        }
        return finalMoves;
    }
    public static ArrayList<String> KnightMove(Board board, Square toBeMoved, ArrayList<String> whitePieces, ArrayList<String> blackPieces) {

        //Get all theoretical moves that knight can make
        ArrayList<String> pseudoMoves = KnightAttacks(board, SquareToString(toBeMoved));
        ArrayList<String> finalMoves = new ArrayList<>();
        boolean pieceIsWhite = (Character.isUpperCase(board.getPiece(toBeMoved.getRow(), toBeMoved.getCol())));
        //Simulate move
        Board tempBoard;
        for (String move : pseudoMoves) {
            tempBoard = CopyBoard(board);
            ArrayList<String> newBlackPieces = new ArrayList<>();
            ArrayList<String> newWhitePieces = new ArrayList<>();
            Square moveSquare = StringToSquare(move);
            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
            if (pieceIsWhite) tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'N');
            else tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'n');
            if (pieceIsWhite) {
                newWhitePieces = CreateNewPieceList(tempBoard, whitePieces, moveSquare);
                newBlackPieces.addAll(blackPieces);
            }
            else {
                newBlackPieces = CreateNewPieceList(tempBoard, blackPieces, moveSquare);
                newWhitePieces.addAll(whitePieces);
            }
            boolean isCheck = CheckIfCheck(tempBoard, newWhitePieces, newBlackPieces, moveSquare);
            if (!isCheck) finalMoves.add(move);
        }
        return finalMoves;
    }
    public static ArrayList<String> RookMove(Board board, Square toBeMoved, ArrayList<String> whitePieces, ArrayList<String> blackPieces) {

        //Get theoretical moves
        ArrayList<String> pseudoMoves = RookAttacks(board, SquareToString(toBeMoved));
        ArrayList<String> finalMoves = new ArrayList<>();
        boolean pieceIsWhite = (Character.isUpperCase(board.getPiece(toBeMoved.getRow(), toBeMoved.getCol())));
        //Simulate move
        Board tempBoard;
        for (String move : pseudoMoves) {
            ArrayList<String> newBlackPieces = new ArrayList<>();
            ArrayList<String> newWhitePieces = new ArrayList<>();
            tempBoard = CopyBoard(board);
            Square moveSquare = StringToSquare(move);
            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
            if (pieceIsWhite) tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'R');
            else tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'r');
            if (pieceIsWhite) {
                newWhitePieces = CreateNewPieceList(tempBoard, whitePieces, moveSquare);
                newBlackPieces.addAll(blackPieces);
            }
            else {
                newBlackPieces = CreateNewPieceList(tempBoard, blackPieces, moveSquare);
                newWhitePieces.addAll(whitePieces);
            }
            boolean isCheck = CheckIfCheck(tempBoard, newWhitePieces, newBlackPieces, moveSquare);
            if (!isCheck) finalMoves.add(move);
        }
        return finalMoves;
    }
    public static ArrayList<String> BishopMove(Board board, Square toBeMoved, ArrayList<String> whitePieces, ArrayList<String> blackPieces) {

        //Get theoretical moves
        ArrayList<String> pseudoMoves = BishopAttacks(board, SquareToString(toBeMoved));
        ArrayList<String> finalMoves = new ArrayList<>();
        boolean pieceIsWhite = (Character.isUpperCase(board.getPiece(toBeMoved.getRow(), toBeMoved.getCol())));
        //Simulate move
        Board tempBoard;
        for (String move : pseudoMoves) {
            tempBoard = CopyBoard(board);
            ArrayList<String> newBlackPieces = new ArrayList<>();
            ArrayList<String> newWhitePieces = new ArrayList<>();
            Square moveSquare = StringToSquare(move);
            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
            if (pieceIsWhite) tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'B');
            else tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'b');
            if (pieceIsWhite) {
                newWhitePieces = CreateNewPieceList(tempBoard, whitePieces, moveSquare);
                newBlackPieces.addAll(blackPieces);
            }
            else {
                newBlackPieces = CreateNewPieceList(tempBoard, blackPieces, moveSquare);
                newWhitePieces.addAll(whitePieces);
            }
            boolean isCheck = CheckIfCheck(tempBoard, newWhitePieces, newBlackPieces, moveSquare);
            if (!isCheck) finalMoves.add(move);
        }
        return finalMoves;
    }
    public static ArrayList<String> QueenMove(Board board, Square toBeMoved, ArrayList<String> whitePieces, ArrayList<String> blackPieces) {

        //Queen moves like a rook and bishop
        ArrayList<String> rookMoves = RookMove(board, toBeMoved, whitePieces, blackPieces);
        ArrayList<String> bishopMoves = BishopMove(board, toBeMoved, whitePieces, blackPieces);
        ArrayList<String> finalMoves =  new ArrayList<>();
        finalMoves.addAll(rookMoves);
        finalMoves.addAll(bishopMoves);
        return finalMoves;
    }
    public static boolean CheckIfCheck(Board tempBoard,  ArrayList<String> whitePieces, ArrayList<String> blackPieces, Square destinationSquare) {

        //Determine attacking colour
        boolean blackAttack = false;
        ArrayList<String> pieceAttacks;
        ArrayList<String> allAttacks = new ArrayList<>();
        //If white piece is the one that got moved, black is attacking, and vice versa
        if (Character.isUpperCase(tempBoard.getPiece(destinationSquare.getRow(), destinationSquare.getCol()))) blackAttack = true;
        if (blackAttack) {
            //For each black piece, get its attacks, and if any are attacking the king then it's check
            for (String piece : blackPieces) {
                //Each piece is represesnted as coordinate: "e7". Take each coordinate, convert to board position, check board position
                //for piece type (represented by letter) and get its attacks
                Square attackSquare =  StringToSquare(piece);
                switch (tempBoard.getPiece(attackSquare.getRow(), attackSquare.getCol())) {
                    case ('p'):
                        pieceAttacks = PawnAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('r'):
                        pieceAttacks = RookAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('b'):
                        pieceAttacks = BishopAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('n'):
                        pieceAttacks = KnightAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('q'):
                        pieceAttacks = QueenAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('k'):
                        pieceAttacks = KingAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;

                }

            }
            //Once we have all the attacks, check that none are attacking the king square
            //Find king
            String kingSquare = null;
            for (String piece : whitePieces) {
                Square pieceSquare =  StringToSquare(piece);
                if (tempBoard.getPiece(pieceSquare.getRow(), pieceSquare.getCol()) == 'K') {
                    kingSquare = piece;
                }
            }
            for (String attack : allAttacks) {
                if (attack.equals(kingSquare)) return true;
            }
            return false;

        }
        else {
            //For each white piece, do the same
            for (String piece : whitePieces) {
                Square attackSquare =  StringToSquare(piece);
                switch (tempBoard.getPiece(attackSquare.getRow(), attackSquare.getCol())) {
                    case ('P'):
                        pieceAttacks = PawnAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('R'):
                        pieceAttacks = RookAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('B'):
                        pieceAttacks = BishopAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('N'):
                        pieceAttacks = KnightAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('Q'):
                        pieceAttacks = QueenAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('K'):
                        pieceAttacks = KingAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;

                }

            }
            String kingSquare = null;
            for (String piece : blackPieces) {
                Square pieceSquare =  StringToSquare(piece);
                if (tempBoard.getPiece(pieceSquare.getRow(), pieceSquare.getCol()) == 'k') {
                    kingSquare = piece;
                }
            }
            for (String attack : allAttacks) {
                if (attack.equals(kingSquare)) return true;
            }
            return false;
        }
    }
    public static ArrayList<String> PawnAttacks(Board board, String piece) {

        //Create list of attacks
        ArrayList<String> attacks = new ArrayList<>();
        //Get square of piece
        Square pieceSquare = StringToSquare(piece);
        //Check if piece is white or black
        boolean pieceIsWhite = false;
        Integer[][] attackOffsets = new Integer[2][2];
        //Generate moves depending on colour
        if (Character.isUpperCase(board.getPiece(pieceSquare.getRow(), pieceSquare.getCol()))) pieceIsWhite = true;
        if (pieceIsWhite) {attackOffsets[0][0] = 1; attackOffsets[0][1] = -1; attackOffsets[1][0] = 1; attackOffsets[1][1] = 1;}
        else {attackOffsets[0][0] = -1; attackOffsets[0][1] = -1; attackOffsets[1][0] = -1; attackOffsets[1][1] = 1;}
        //Create the attacking squares for each offset
        for (Integer[] offset : attackOffsets) {
            //Get new square coordinates
            int newRow = pieceSquare.getRow() + offset[0];
            int newCol = pieceSquare.getCol() + offset[1];

            //Check square in bounds
            if  (newRow >= 0 && newRow < 8 && newCol >= 0 && newCol < 8) {

                //If in bounds, check if attacking an empty square. If so, add as attack
                if (board.getPiece(newRow, newCol) == '.') attacks.add(CoordinateToString(newRow, newCol));

                //Else, check the attacking square is not occupied by friendly piece (not white piece, white piece or black piece, black piece)
                else if (!(Character.isUpperCase(board.getPiece(newRow, newCol)) && pieceIsWhite) && !(Character.isLowerCase(board.getPiece(newRow, newCol)) && !pieceIsWhite)) {
                    //Mismatch colours
                    attacks.add(CoordinateToString(newRow, newCol));
                }
            }
        }
        return attacks;
    }
    public static ArrayList<String> RookAttacks(Board board, String piece) {

        //Create list of attacks
        ArrayList<String> attacks = new ArrayList<>();
        //Get square of piece
        Square pieceSquare = StringToSquare(piece);
        //Check if piece is white or black
        boolean pieceIsWhite = false;
        //The 4 directions of attack - Up, Down, Left, Right
        Integer[][] attackOffsets = {{1,0}, {-1, 0}, {0, -1} , {0, 1}};
        //Find piece colour
        if (Character.isUpperCase(board.getPiece(pieceSquare.getRow(), pieceSquare.getCol()))) pieceIsWhite = true;
        //Boolean to indicate search for a given direction is finished
        boolean finished;
        //For each direction, add each move along the line until the line reaches a friendly piece or the first enemy piece
        for (Integer[] direction : attackOffsets) {
            //Reset original position
            finished = false;
            int newRow = pieceSquare.getRow();
            int newCol = pieceSquare.getCol();
            do {
                //iterate over direction
                newRow = newRow + direction[0];
                newCol = newCol + direction[1];
                //Check within bounds of board. If not, direction is finished
                if (newRow >= 0 && newRow < 8 && newCol >= 0 && newCol < 8) {
                    //If empty square, add it to attacks and keep iterating
                    if (board.getPiece(newRow, newCol) == '.') attacks.add(CoordinateToString(newRow, newCol));
                        //If the piece on the board is white and piece is white, finish without adding the move
                    else if (Character.isUpperCase(board.getPiece(newRow, newCol)) && pieceIsWhite) finished = true;
                        //Same for black
                    else if (Character.isLowerCase(board.getPiece(newRow, newCol)) && !pieceIsWhite)  finished = true;
                        //Last case is a mismatch. Add the square as an attack and finish
                    else {
                        attacks.add(CoordinateToString(newRow, newCol));
                        finished = true;
                    }
                }
                else finished = true;
            } while (!finished);
        }
        return attacks;
    }
    public static ArrayList<String> BishopAttacks(Board board, String piece) {

        //Create list of attacks
        ArrayList<String> attacks = new ArrayList<>();
        //Get square of piece
        Square pieceSquare = StringToSquare(piece);
        //Check if piece is white or black
        boolean pieceIsWhite = false;
        //The 4 directions of attack - Up Right, Down Left, Up Left, Down Right
        Integer[][] attackOffsets = {{1,1}, {-1, -1}, {1, -1} , {-1, 1}};
        //Find piece colour
        if (Character.isUpperCase(board.getPiece(pieceSquare.getRow(), pieceSquare.getCol()))) pieceIsWhite = true;
        //Boolean to indicate search for a given direction is finished
        boolean finished;
        //For each direction, add each move along the line until the line reaches a friendly piece or the first enemy piece
        for (Integer[] direction : attackOffsets) {
            //Reset original position
            finished = false;
            int newRow = pieceSquare.getRow();
            int newCol = pieceSquare.getCol();
            do {
                //iterate over direction
                newRow = newRow + direction[0];
                newCol = newCol + direction[1];
                //Check within bounds of board. If not, direction is finished
                if (newRow >= 0 && newRow < 8 && newCol >= 0 && newCol < 8) {
                    //If empty square, add it to attacks and keep iterating
                    if (board.getPiece(newRow, newCol) == '.') attacks.add(CoordinateToString(newRow, newCol));
                        //If the piece on the board is white and piece is white, finish without adding the move
                    else if (Character.isUpperCase(board.getPiece(newRow, newCol)) && pieceIsWhite) finished = true;
                        //Same for black
                    else if (Character.isLowerCase(board.getPiece(newRow, newCol)) && !pieceIsWhite)  finished = true;
                        //Last case is a mismatch. Add the square as an attack and finish
                    else {
                        attacks.add(CoordinateToString(newRow, newCol));
                        finished = true;
                    }
                }
                else finished = true;
            } while (!finished);
        }
        return attacks;
    }
    public static ArrayList<String> QueenAttacks(Board board, String piece) {

        //Queen attacks like a rook and bishop. Get rook and bishop attacks, add both to 1 list
        ArrayList<String> rookAttacks = RookAttacks(board, piece);
        ArrayList<String> bishopAttacks = BishopAttacks(board, piece);
        ArrayList<String> attacks = new ArrayList<>();
        attacks.addAll(rookAttacks);
        attacks.addAll(bishopAttacks);
        return attacks;
    }
    public static ArrayList<String> KnightAttacks(Board board, String piece) {

        //Create list of attacks
        ArrayList<String> attacks = new ArrayList<>();
        //Get square of piece
        Square pieceSquare = StringToSquare(piece);
        //Check if piece is white or black
        boolean pieceIsWhite = false;
        //The 4 directions of attack - Up, Down, Left, Right
        Integer[][] attackOffsets = {{2,-1}, {2, 1}, {-2, -1} , {-2, 1}, {1,2}, {-1, 2}, {1, -2} , {-1, -2}};
        //Find piece colour
        if (Character.isUpperCase(board.getPiece(pieceSquare.getRow(), pieceSquare.getCol()))) pieceIsWhite = true;
        //Go over every move
        for (Integer[] direction : attackOffsets) {
            //Get new square
            int newRow = pieceSquare.getRow() + direction[0];
            int newCol = pieceSquare.getCol() + direction[1];
            //Check within bounds of board
            if (newRow >= 0 && newRow < 8 && newCol >= 0 && newCol < 8) {
                //If empty square, add it to attacks
                if (board.getPiece(newRow, newCol) == '.') attacks.add(CoordinateToString(newRow, newCol));
                //If the piece on the board is white and piece is white, not an attack
                else if (Character.isUpperCase(board.getPiece(newRow, newCol)) && pieceIsWhite);
                //Same for black
                else if (Character.isLowerCase(board.getPiece(newRow, newCol)) && !pieceIsWhite);
                //Last case is a mismatch. Add the square as an attack and finish
                else {
                    attacks.add(CoordinateToString(newRow, newCol));
                }
            }
        }
        return attacks;
    }
    public static ArrayList<String> KingAttacks(Board board, String piece) {

        //Create list of attacks
        ArrayList<String> attacks = new ArrayList<>();
        //Get square of piece
        Square pieceSquare = StringToSquare(piece);
        //Check if piece is white or black
        boolean pieceIsWhite = false;
        //The 4 directions of attack - Up, Down, Left, Right
        Integer[][] attackOffsets = {{1,-1}, {1, 0}, {1, 1} , {0, -1}, {0,1}, {-1, -1}, {-1, 0} , {-1, 1}};
        //Find piece colour
        if (Character.isUpperCase(board.getPiece(pieceSquare.getRow(), pieceSquare.getCol()))) pieceIsWhite = true;
        //Go over every move
        for (Integer[] direction : attackOffsets) {
            //Get new square
            int newRow = pieceSquare.getRow() + direction[0];
            int newCol = pieceSquare.getCol() + direction[1];
            //Check within bounds of board
            if (newRow >= 0 && newRow < 8 && newCol >= 0 && newCol < 8) {
                //If empty square, add it to attacks
                if (board.getPiece(newRow, newCol) == '.') attacks.add(CoordinateToString(newRow, newCol));
                    //If the piece on the board is white and piece is white, not an attack
                else if (Character.isUpperCase(board.getPiece(newRow, newCol)) && pieceIsWhite);
                    //Same for black
                else if (Character.isLowerCase(board.getPiece(newRow, newCol)) && !pieceIsWhite);
                    //Last case is a mismatch. Add the square as an attack and finish
                else {
                    attacks.add(CoordinateToString(newRow, newCol));
                }
            }
        }
        return attacks;
    }
    public static ArrayList<String> CastlingCheck(Board board, ArrayList<String> whitePieces,  ArrayList<String> blackPieces, Square toBeMoved, boolean a1Castling, boolean h1Castling, boolean a8Castling, boolean h8Castling) {

        ArrayList<String> castling =  new ArrayList<>();
        ArrayList<String> newWhitePieces = new ArrayList<>();
        ArrayList<String> newBlackPieces = new ArrayList<>();
        //For castling, king cannot be in check, king or rooks haven't moved, doesn't pass through check and squares between are empty
        //Check if white or black king
        boolean pieceIsWhite = false;
        boolean check;
        boolean biggerCheck = false;
        if (Character.isUpperCase(board.getPiece(toBeMoved.getRow(), toBeMoved.getCol()))) pieceIsWhite = true;
        //For white king
        if (pieceIsWhite) {
            //Check if king is currently in check
            boolean kingInCheck = CheckIfCheck(board, whitePieces, blackPieces, toBeMoved);
            if (!kingInCheck) {
                //Check if left rook has moved
                if (a1Castling) {
                    //For each square
                    String[] squares = {"d1", "c1", "b1"};
                    for (String square : squares) {
                        Square moveSquare = StringToSquare(square);
                        Board tempBoard = CopyBoard(board);
                        //Check it's empty
                        if (square.equals("b1")) {
                            if (board.getPiece(moveSquare.getRow(), moveSquare.getCol()) != '.') {biggerCheck = true;}
                        }
                        else if (board.getPiece(moveSquare.getRow(), moveSquare.getCol()) == '.') {
                            //Simulate the move and check if king would be in check
                            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
                            tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'K');
                            newWhitePieces = CreateNewPieceList(tempBoard, whitePieces, moveSquare);
                            check = CheckIfCheck(tempBoard, newWhitePieces, blackPieces, moveSquare);
                            if (check) biggerCheck  = true;
                        }
                        else biggerCheck = true;
                    }
                    if (!biggerCheck) castling.add("O-O-O");
                }
                biggerCheck = false;
                //Check if right rook has moved
                if (h1Castling) {
                    //For each square
                    String[] squares = {"f1", "g1"};
                    for (String square : squares) {
                        Square moveSquare = StringToSquare(square);
                        Board tempBoard = CopyBoard(board);
                        //Check it's empty
                        if (board.getPiece(moveSquare.getRow(), moveSquare.getCol()) == '.') {
                            //Simulate the move and check if king would be in check
                            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
                            tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'K');
                            newWhitePieces = CreateNewPieceList(tempBoard, whitePieces, moveSquare);
                            check = CheckIfCheck(tempBoard, newWhitePieces, blackPieces, moveSquare);
                            if (check) biggerCheck  = true;
                        }
                        else biggerCheck = true;
                    }
                    if (!biggerCheck) castling.add("O-O");
                }
            }

        }
        else {
            //Check if king is currently in check
            boolean kingInCheck = CheckIfCheck(board, whitePieces, blackPieces, toBeMoved);
            if (!kingInCheck) {
                //Check if left rook has moved
                if (a8Castling) {
                    //For each square
                    String[] squares = {"d8", "c8", "b8"};
                    for (String square : squares) {
                        Square moveSquare = StringToSquare(square);
                        Board tempBoard = CopyBoard(board);
                        //Check it's empty
                        if (square.equals("b8")) {
                            if (board.getPiece(moveSquare.getRow(), moveSquare.getCol()) != '.') {biggerCheck = true;}
                        }
                        else if (board.getPiece(moveSquare.getRow(), moveSquare.getCol()) == '.') {
                            //Simulate the move and check if king would be in check
                            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
                            tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'k');
                            newBlackPieces = CreateNewPieceList(tempBoard, blackPieces, moveSquare);
                            check = CheckIfCheck(tempBoard, whitePieces, newBlackPieces, moveSquare);
                            if (check) biggerCheck  = true;
                        }
                        else biggerCheck = true;
                    }
                    if (!biggerCheck) castling.add("O-O-O");
                }
                biggerCheck = false;
                //Check if right rook has moved
                if (h8Castling) {
                    //For each square
                    String[] squares = {"f8", "g8"};
                    for (String square : squares) {
                        Square moveSquare = StringToSquare(square);
                        Board tempBoard = CopyBoard(board);
                        //Check it's empty
                        if (board.getPiece(moveSquare.getRow(), moveSquare.getCol()) == '.') {
                            //Simulate the move and check if king would be in check
                            tempBoard.setPiece(toBeMoved.getRow(), toBeMoved.getCol(), '.');
                            tempBoard.setPiece(moveSquare.getRow(), moveSquare.getCol(), 'k');
                            newBlackPieces = CreateNewPieceList(tempBoard, blackPieces, moveSquare);
                            check = CheckIfCheck(tempBoard, whitePieces, newBlackPieces, moveSquare);
                            if (check) biggerCheck = true;
                        }
                        else biggerCheck = true;
                    }
                    if (!biggerCheck) castling.add("O-O");
                }
            }
        }
        return castling;
    }
    public static ArrayList<ArrayList<String>> AllMoves(Board board, boolean whiteMove, ArrayList<String> whitePieces, ArrayList<String> blackPieces, String enPassantSquare, boolean a1Castling, boolean h1Castling, boolean a8Castling, boolean h8Castling) {

        //Get all the moves
        ArrayList<ArrayList<String>> moves = new ArrayList<>();
        ArrayList<String> pieceMoves;
        //If white moves next, get all the moves for the white pieces
        if (whiteMove) {
            for (String piece : whitePieces) {
                ArrayList<String> newMoves= new ArrayList<>();
                newMoves.add(piece);
                switch (board.getPiece(StringToSquare(piece).getRow(), StringToSquare(piece).getCol())) {
                    case 'P':
                        pieceMoves = (PawnMove(board, StringToSquare(piece), whitePieces, blackPieces, enPassantSquare));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'R':
                        pieceMoves = (RookMove(board, StringToSquare(piece), whitePieces, blackPieces));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'B':
                        pieceMoves = (BishopMove(board, StringToSquare(piece), whitePieces, blackPieces));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'N':
                        pieceMoves = (KnightMove(board, StringToSquare(piece), whitePieces, blackPieces));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'Q':
                        pieceMoves = (QueenMove(board, StringToSquare(piece), whitePieces, blackPieces));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'K':
                        pieceMoves = (KingMove(board, StringToSquare(piece), whitePieces, blackPieces, a1Castling, h1Castling, a8Castling, h8Castling));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;

                }

            }
        }
        else {
            for (String piece : blackPieces) {
                ArrayList<String> newMoves= new ArrayList<>();
                newMoves.add(piece);
                switch (board.getPiece(StringToSquare(piece).getRow(), StringToSquare(piece).getCol())) {
                    case 'p':
                        pieceMoves = (PawnMove(board, StringToSquare(piece), whitePieces, blackPieces, enPassantSquare));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'r':
                        pieceMoves = (RookMove(board, StringToSquare(piece), whitePieces, blackPieces));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'b':
                        pieceMoves = (BishopMove(board, StringToSquare(piece), whitePieces, blackPieces));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'n':
                        pieceMoves = (KnightMove(board, StringToSquare(piece), whitePieces, blackPieces));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'q':
                        pieceMoves = (QueenMove(board, StringToSquare(piece), whitePieces, blackPieces));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;
                    case 'k':
                        pieceMoves = (KingMove(board, StringToSquare(piece), whitePieces, blackPieces, a1Castling, h1Castling, a8Castling, h8Castling));
                        newMoves.addAll(pieceMoves);
                        moves.add(newMoves);
                        break;

                }
            }
        }
        return moves;
    }
    public static Board CopyBoard(Board board) {
        Board newBoard = new Board();
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                newBoard.setPiece(row, col, board.getPiece(row, col));
            }
        }
        return  newBoard;
    }
    public static ArrayList<String> CreateNewPieceList (Board board, ArrayList<String> pieces, Square moveSquare) {

        //Create a list of the updated pieces to be passed temporarily into functions for move gathering, etc
        ArrayList<String> newPieces = new ArrayList<>();
        //If a piece exists on the new board where the list shows, keep it in the new list. Otherwise, don't add it. Then add the piece that has moved on the moveSquare
        for (String piece : pieces) {
            Square pieceSquare = StringToSquare(piece);
            //Add all the unchanged pieces
            if (board.getPiece(pieceSquare.getRow(), pieceSquare.getCol()) != '.') newPieces.add(piece);
        }
        //Add the new piece
        newPieces.add(SquareToString(moveSquare));
        return newPieces;
    }
    public static String CoordinateToString(int row, int col) {
        StringBuilder stringBuilder = new StringBuilder();
        //Variables to store the letter and number of the square
        String letter = Character.toString(col + 97);
        String number = Character.toString(row + 49);
        //Write square to string builder
        stringBuilder.append(letter);
        stringBuilder.append(number);
        return stringBuilder.toString();
    }
    public static Square StringToSquare(String coordinate) {
        //row is number, column is letter
        int row = Integer.parseInt(coordinate.substring(1,2)) - 1;
        char letter = coordinate.charAt(0);
        int col = letter - 'a';
        return new Square(row, col);
    }
    public static String SquareToString(Square square) {
        StringBuilder stringBuilder = new StringBuilder();
        int row = square.getRow();
        int col = square.getCol();
        //letter is column
        String letter = Character.toString(col + 97);
        //number is the row
        String number = Character.toString(row + 49);
        stringBuilder.append(letter);
        stringBuilder.append(number);
        return stringBuilder.toString();
    }
    public static boolean CheckIfCheckmate(Board tempBoard,  ArrayList<String> whitePieces, ArrayList<String> blackPieces, Square destinationSquare) {

        //Determine attacking colour
        boolean blackAttack = true;
        ArrayList<String> pieceAttacks;
        ArrayList<String> allAttacks = new ArrayList<>();
        //If white piece is the one that got moved, white is attacking
        if (Character.isUpperCase(tempBoard.getPiece(destinationSquare.getRow(), destinationSquare.getCol()))) blackAttack = false;
        if (blackAttack) {
            //For each black piece, get its attacks, and if any are attacking the king then it's check
            for (String piece : blackPieces) {
                //Each piece is represesnted as coordinate: "e7". Take each coordinate, convert to board position, check board position
                //for piece type (represented by letter) and get its attacks
                Square attackSquare =  StringToSquare(piece);
                switch (tempBoard.getPiece(attackSquare.getRow(), attackSquare.getCol())) {
                    case ('p'):
                        pieceAttacks = PawnAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('r'):
                        pieceAttacks = RookAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('b'):
                        pieceAttacks = BishopAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('n'):
                        pieceAttacks = KnightAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('q'):
                        pieceAttacks = QueenAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('k'):
                        pieceAttacks = KingAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;

                }

            }
            //Once we have all the attacks, check that none are attacking the king square
            //Find king
            String kingSquare = null;
            for (String piece : whitePieces) {
                Square pieceSquare =  StringToSquare(piece);
                if (tempBoard.getPiece(pieceSquare.getRow(), pieceSquare.getCol()) == 'K') {
                    kingSquare = piece;
                }
            }
            for (String attack : allAttacks) {
                if (attack.equals(kingSquare)) return true;
            }
            return false;

        }
        else {
            //For each white piece, do the same
            for (String piece : whitePieces) {
                Square attackSquare =  StringToSquare(piece);
                switch (tempBoard.getPiece(attackSquare.getRow(), attackSquare.getCol())) {
                    case ('P'):
                        pieceAttacks = PawnAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('R'):
                        pieceAttacks = RookAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('B'):
                        pieceAttacks = BishopAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('N'):
                        pieceAttacks = KnightAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('Q'):
                        pieceAttacks = QueenAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;
                    case ('K'):
                        pieceAttacks = KingAttacks(tempBoard, piece);
                        allAttacks.addAll(pieceAttacks);
                        break;

                }

            }
            String kingSquare = null;
            for (String piece : blackPieces) {
                Square pieceSquare =  StringToSquare(piece);
                if (tempBoard.getPiece(pieceSquare.getRow(), pieceSquare.getCol()) == 'k') {
                    kingSquare = piece;
                }
            }
            for (String attack : allAttacks) {
                if (attack.equals(kingSquare)) return true;
            }
            return false;
        }
    }
    public static GameState SelfHashPosition(GameState gameState) {
        //Get required variables
        Board board = gameState.getBoard();
        StringBuilder stringBuilder = new StringBuilder();
        String enPassantSquareString = gameState.getEnPassantSquareString();
        boolean a1Castling = gameState.getA1Castling();
        boolean h1Castling = gameState.getH1Castling();
        boolean a8Castling = gameState.getA8Castling();
        boolean h8Castling = gameState.getH8Castling();
        boolean whiteMovesNext;
        if (gameState.getTurnCounter() == 0) {
            whiteMovesNext = gameState.getWhiteMove();
        }
        else {whiteMovesNext = !gameState.getWhiteMove();}
        ArrayList<Hash> hashTable = gameState.getHashTable();
        StringBuilder gameNotation = gameState.getGameNotation();
        String hash = GetHashString(board, enPassantSquareString, a1Castling, h1Castling, a8Castling, h8Castling, whiteMovesNext);
        boolean exists = false;
        for (Hash singleHash : hashTable) {
            if (singleHash.getHashedPosition().equals(hash)) {
                exists = true;
                singleHash.increment();
                if (singleHash.getCount() >= 3) {
                    gameNotation.append("1/2-1/2");
                    gameState.setRepetitionDraw(true);
                }
                break;
            }
        }
        if (!exists) {
            Hash newHash = new Hash(hash, 1);
            hashTable.add(newHash);
        }
        return gameState;
    }
    public static GameState LoadPosition(String FEN) {
        //Take in a FEN position to load in
        String[] splitFEN = FEN.split(" ");
        //First get the board position and add to piece lists
        ArrayList<String> whitePieces = new ArrayList<>();
        ArrayList<String> blackPieces = new ArrayList<>();
        Board board = new Board();
        String[] boardRows = splitFEN[0].split("/");
        int row = 8;
        for (String boardRow : boardRows) {
            int column = 0;
            row--;
            for (int i = 0; i < boardRow.length(); i++) {
                switch (boardRow.charAt(i)) {
                    case 'P':
                    case 'R':
                    case 'N':
                    case 'B':
                    case 'Q':
                    case 'K':
                        board.setPiece(row, column, boardRow.charAt(i));
                        whitePieces.add(CoordinateToString(row, column));
                        column++;
                        break;
                    case 'p':
                    case 'r':
                    case 'n':
                    case 'b':
                    case 'q':
                    case 'k':
                        board.setPiece(row, column, boardRow.charAt(i));
                        blackPieces.add(CoordinateToString(row, column));
                        column++;
                        break;
                    case '1':
                    case '2':
                    case '3':
                    case '4':
                    case '5':
                    case '6':
                    case '7':
                    case '8':
                        int space = Integer.parseInt(Character.toString(boardRow.charAt(i)));
                        for (int j = 0; j < space; j++) {
                            board.setPiece(row, column, '.');
                            column++;
                        }
                }
            }
        }
        //Now onto who moves next
        boolean whiteMove = false;
        if (splitFEN[1].equals("w")) {whiteMove = true;}

        //Onto castling
        boolean a1Castling = false;
        boolean h1Castling = false;
        boolean a8Castling = false;
        boolean h8Castling = false;
        if (splitFEN[2].contains("Q")) {a1Castling = true;}
        if (splitFEN[2].contains("q")) {a8Castling = true;}
        if (splitFEN[2].contains("K")) {h1Castling = true;}
        if (splitFEN[2].contains("k")) {h8Castling = true;}

        //En passant
        String enPassantSquareString;
        if (!splitFEN[3].equals("-")) {enPassantSquareString = splitFEN[3];}
        else {enPassantSquareString = null;}

        //Halfmoves
        int moveCount100 = Integer.parseInt(splitFEN[4]);

        //Full moves
        int turnCounter = Integer.parseInt(splitFEN[5]);

        GameState gameState = new GameState(board, whiteMove, enPassantSquareString, whitePieces, blackPieces, a1Castling, h1Castling, a8Castling, h8Castling, moveCount100, new ArrayList<>(), new StringBuilder(), turnCounter, whiteMove);
        return gameState;
    }
    public static void TrainModel() {
        while (true) {
            //Initially just testing an idea. Hence model has 3 parameters, and a depth of 1
            //Instantiate models with temp values (real values will be read from files)
            PlayingModel bestModel = new PlayingModel(1000, 1000, 1000, 1000, 1000, 1000, 1000, 1000);
            PlayingModel currentModel = new PlayingModel(1000, 1000, 1000, 1000, 1000, 1000, 1000, 1000);
            //Read in the best model so far from file
            bestModel = InitiateModel(bestModel, true);
            //Read in the current model being worked on
            currentModel = InitiateModel(currentModel, false);
            //During training, current model plays best many times, and average win/loss reward. If positive, update best as current (WIP solution)
            //Reward formula = 100 * (0.95 ^ (Turns taken / 2)), negative for loss. Draw = 0 reward. (Idk if this works at all but it's a start)
            //For now random move is best model
            int noOfGamesToGetBetterModel = 100; //Models play 10000 games, if one has a positive reward it (in theory) is better
            double reward = 0;
            int wins = 0;
            int losses = 0;
            int draws = 0;
            //Set up game
            //Play half of the games as white
            for (int i = 0; i < noOfGamesToGetBetterModel / 2; i++) {
                //Set up variables for GameState
                Board board = new Board();
                boolean modelIsWhite = true;
                String enPassantSquare = null;
                ArrayList<String> whitePieces = new ArrayList<>();
                whitePieces.add("a1");whitePieces.add("b1");whitePieces.add("c1");whitePieces.add("d1");whitePieces.add("e1");whitePieces.add("f1");whitePieces.add("g1");whitePieces.add("h1");
                whitePieces.add("a2");whitePieces.add("b2");whitePieces.add("c2");whitePieces.add("d2");whitePieces.add("e2");whitePieces.add("f2");whitePieces.add("g2");whitePieces.add("h2");
                ArrayList<String> blackPieces = new ArrayList<>();
                blackPieces.add("a7");blackPieces.add("b7");blackPieces.add("c7");blackPieces.add("d7");blackPieces.add("e7");blackPieces.add("f7");blackPieces.add("g7");blackPieces.add("h7");
                blackPieces.add("a8");blackPieces.add("b8");blackPieces.add("c8");blackPieces.add("d8");blackPieces.add("e8");blackPieces.add("f8");blackPieces.add("g8");blackPieces.add("h8");
                boolean a1Castling = true;
                boolean h1Castling = true;
                boolean a8Castling = true;
                boolean h8Castling = true;
                int moveCount100 = 0;
                ArrayList<Hash> hashTable = new ArrayList<>();
                StringBuilder gameNotation = new StringBuilder();
                int turnCounter = 0;
                GameState gameState = new GameState(board, modelIsWhite, enPassantSquare, whitePieces, blackPieces, a1Castling, h1Castling, a8Castling, h8Castling, moveCount100, hashTable, gameNotation, turnCounter, true);
                SelfHashPosition(gameState);
                boolean finished = false;
                //Run the game loop until checkmate (done this way to avoid my other implementation which ran into stack overflow)
                while (!finished) {
                    //Determine if white moves next (model) or black (random)
                    if (gameState.getWhiteMove()) {gameState = ModelMoveImprovedNoGUI(gameState, currentModel);}
                    else {gameState = ModelMoveImprovedNoGUI(gameState, bestModel);}
                    //Check for draw and checkmate
                    if (gameState.getWhiteWin()) {
                        System.out.println("White (current) wins!");
                        System.out.println(gameState.getGameNotation());
                        System.out.println(i);
                        finished = true;
                        //Update reward. There will be number errors, but hopefully small enough to not impact the program too much
                        //With enough games, the little errors should cancel out (if model wins and loses equally) or be stacked on one side (if model wins / loses more than the other)
                        //which wouldn't change the overall outcome of the model being better or worse
                        reward += 100 * Math.pow(0.95, Math.round((gameState.getTurnCounter() + 1) / 2));
                        wins++;
                    }
                    else if (gameState.getBlackWin()) {
                        System.out.println("Black (best) wins!");
                        System.out.println(gameState.getGameNotation());
                        System.out.println(i);
                        finished = true;
                        reward -= 100 * Math.pow(0.95, Math.round((gameState.getTurnCounter() + 1) / 2));
                        losses++;
                    }
                    else if (gameState.getStalemate()) {
                        System.out.println("Stalemate!");
                        System.out.println(gameState.getGameNotation());
                        System.out.println(i);
                        finished = true;
                        draws++;
                    }
                    else if (gameState.getMoveRule50()) {
                        System.out.println("Draw by 50 move rule!");
                        System.out.println(gameState.getGameNotation());
                        System.out.println(i);
                        finished = true;
                        draws++;
                    }
                    else if (gameState.getRepetitionDraw()) {
                        System.out.println("Draw by repetition!");
                        System.out.println(gameState.getGameNotation());
                        System.out.println(i);
                        finished = true;
                        draws++;
                    }
                }
            }
            //Now play half as black
            for (int i = 0; i < noOfGamesToGetBetterModel / 2; i++) {
                //Set up variables for GameState
                Board board = new Board();
                boolean modelIsWhite = false;
                String enPassantSquare = null;
                ArrayList<String> whitePieces = new ArrayList<>();
                whitePieces.add("a1");whitePieces.add("b1");whitePieces.add("c1");whitePieces.add("d1");whitePieces.add("e1");whitePieces.add("f1");whitePieces.add("g1");whitePieces.add("h1");
                whitePieces.add("a2");whitePieces.add("b2");whitePieces.add("c2");whitePieces.add("d2");whitePieces.add("e2");whitePieces.add("f2");whitePieces.add("g2");whitePieces.add("h2");
                ArrayList<String> blackPieces = new ArrayList<>();
                blackPieces.add("a7");blackPieces.add("b7");blackPieces.add("c7");blackPieces.add("d7");blackPieces.add("e7");blackPieces.add("f7");blackPieces.add("g7");blackPieces.add("h7");
                blackPieces.add("a8");blackPieces.add("b8");blackPieces.add("c8");blackPieces.add("d8");blackPieces.add("e8");blackPieces.add("f8");blackPieces.add("g8");blackPieces.add("h8");
                boolean a1Castling = true;
                boolean h1Castling = true;
                boolean a8Castling = true;
                boolean h8Castling = true;
                int moveCount100 = 0;
                ArrayList<Hash> hashTable = new ArrayList<>();
                StringBuilder gameNotation = new StringBuilder();
                int turnCounter = 0;
                GameState gameState = new GameState(board, modelIsWhite, enPassantSquare, whitePieces, blackPieces, a1Castling, h1Castling, a8Castling, h8Castling, moveCount100, hashTable, gameNotation, turnCounter, true);
                SelfHashPosition(gameState);
                boolean finished = false;
                //Run the game loop until checkmate (done this way to avoid my other implementation which ran into stack overflow)
                while (!finished) {
                    //Determine if white moves next (model) or black (random)
                    if (gameState.getWhiteMove()) {gameState = ModelMoveImprovedNoGUI(gameState, bestModel);}
                    else {gameState = ModelMoveImprovedNoGUI(gameState, currentModel);}
                    //Check for draw and checkmate
                    if (gameState.getWhiteWin()) {
                        System.out.println("White (best) wins!");
                        System.out.println(gameState.getGameNotation());
                        finished = true;
                        reward -= 100 * Math.pow(0.95, Math.round((gameState.getTurnCounter() + 1) / 2));
                        losses++;
                    }
                    else if (gameState.getBlackWin()) {
                        System.out.println("Black (current) wins!");
                        System.out.println(gameState.getGameNotation());
                        finished = true;
                        reward += 100 * Math.pow(0.95, Math.round((gameState.getTurnCounter() + 1) / 2));
                        wins++;
                    }
                    else if (gameState.getStalemate()) {
                        System.out.println("Stalemate!");
                        System.out.println(gameState.getGameNotation());
                        finished = true;
                        draws++;
                    }
                    else if (gameState.getMoveRule50()) {
                        System.out.println("Draw by 50 move rule!");
                        System.out.println(gameState.getGameNotation());
                        finished = true;
                        draws++;
                    }
                    else if (gameState.getRepetitionDraw()) {
                        System.out.println("Draw by repetition!");
                        System.out.println(gameState.getGameNotation());
                        finished = true;
                        draws++;
                    }
                }
            }
            //Now that the model has played 10000 games against the previous best implementation, we check if it has a positive reward (and is therefore better)
            if (reward > 0) {
                StringBuilder stringBuilder = new StringBuilder();
                try (BufferedReader currentReader = new BufferedReader(new FileReader("CurrentModel.txt"))) {
                    String line;
                    while ((line = currentReader.readLine()) != null) {
                        stringBuilder.append(line + "\n");
                    }
                } catch (IOException e) {
                    System.err.println("Error reading current when trying to write to best");
                }
                stringBuilder.deleteCharAt(stringBuilder.length() - 1);
                try (BufferedWriter bestWriter = new BufferedWriter(new FileWriter("BestModel.txt"))) {
                    bestWriter.write(stringBuilder.toString());
                } catch (IOException e) {
                    System.out.println("Error writing");
                }
            }
            //Now we need to change the current model slightly to play against the best model again
            //For now, pick random field to change by a random double +-
            Random random = new Random();
            int parameterChangeIndex = random.nextInt(7);
            double randomChangeValue = random.nextDouble();
            int multiplier = 1;
            double newWeight = 0;
            if (random.nextBoolean()) {
                multiplier = -1;
            }
            switch (parameterChangeIndex) {
                case 0:
                    newWeight = currentModel.getQueenActivity() + (multiplier * randomChangeValue);
                    currentModel.setQueenActivity(newWeight);
                    break;
                case 1:
                    newWeight = currentModel.getRookActivity() + (multiplier * randomChangeValue);
                    currentModel.setRookActivity(newWeight);
                    break;
                case 2:
                    newWeight = currentModel.getPointsSurroundingKing() + (multiplier * randomChangeValue);
                    currentModel.setPointsSurroundingKing(newWeight);
                    break;
                case 3:
                    newWeight = currentModel.getQueenActivityAdvantage() + (multiplier * randomChangeValue);;
                    currentModel.setQueenActivityAdvantage(newWeight);
                    break;
                case 4:
                    newWeight = currentModel.getRookActivityAdvantage() + (multiplier * randomChangeValue);
                    currentModel.setRookActivityAdvantage(newWeight);
                    break;
                case 5:
                    newWeight = currentModel.getPointsSurroundingKingAdvantage() + (multiplier * randomChangeValue);
                    currentModel.setPointsSurroundingKingAdvantage(newWeight);
                    break;
                case 6:
                    newWeight = currentModel.getMaterialAdvantage() + (multiplier * randomChangeValue);
                    currentModel.setMaterialAdvantage(newWeight);
                    break;
                default:
                    System.out.println("Invalid parameter");
            }
            //Now we save the changes of the current parameter to the file
            StringBuilder stringBuilder = new StringBuilder();
            stringBuilder.append("QueenActivity " + currentModel.getQueenActivity() + "\n");
            stringBuilder.append("RookActivity " + currentModel.getRookActivity() + "\n");
            stringBuilder.append("PointsSurroundingKing " + currentModel.getPointsSurroundingKing() + "\n");
            stringBuilder.append("QueenActivityAdvantage " + currentModel.getQueenActivityAdvantage() + "\n");
            stringBuilder.append("RookActivityAdvantage " + currentModel.getRookActivityAdvantage() + "\n");
            stringBuilder.append("PointsSurroundingKingAdvantage " + currentModel.getPointsSurroundingKingAdvantage() + "\n");
            stringBuilder.append("MaterialAdvantage " +  currentModel.getMaterialAdvantage() + "\n");
            stringBuilder.append("Checkmate " + currentModel.getCheckmate());
            try (BufferedWriter currentWriter = new BufferedWriter(new FileWriter("CurrentModel.txt"))) {
                currentWriter.write(stringBuilder.toString());
            } catch (IOException e) {
                System.out.println("Error writing to current");
            }
            System.out.println(wins);
            System.out.println(draws);
            System.out.println(losses);
        }
    }
    public static GameState PlayerPicksPieceNew(GameState gameState, GUI gui) throws InterruptedException {
        String originSquareString;
        Square originSquare;
        boolean validSquareOnBoard = false;
        boolean pieceIsUsers = false;
        //Check square belongs on board, then check that the piece belongs to player
        do {
            do {
                //Inner loop checks that the square is on the board
                originSquare = gui.getClickedSquare();
                //Check for replay button pressed
                if (originSquare.getRow() == -1 && originSquare.getCol() == -1) {
                    gameState.setTurnCounter(-1);
                    return gameState;
                }
                originSquareString = SquareToString(originSquare);
                //Convert 'e4' into a 2d array coordinate
                originSquare = StringToSquare(originSquareString);
                if ((originSquare.getRow() < 8) && (originSquare.getCol() < 8) && (originSquare.getRow() >= 0) && (originSquare.getCol() >= 0))
                    validSquareOnBoard = true;
            } while (!validSquareOnBoard);
            //Outer loop checks user picks their own respective piece
            if (gameState.getPlayerIsWhite() && Character.isUpperCase(gameState.getBoard().getPiece(originSquare.getRow(), originSquare.getCol())))
                pieceIsUsers = true;
            else if (!gameState.getPlayerIsWhite() && Character.isLowerCase(gameState.getBoard().getPiece(originSquare.getRow(), originSquare.getCol())))
                pieceIsUsers = true;
        } while (!pieceIsUsers);
        gameState.setPieceSymbol(gameState.getBoard().getPiece(originSquare.getRow(), originSquare.getCol()));
        gameState.setOriginSquareString(originSquareString);
        return gameState;
    }
    public static GameState PlayerPicksMoveNew(GameState gameState, GUI gui) throws InterruptedException {
        Scanner input = new Scanner(System.in);
        ArrayList<String> playerMoves = new ArrayList<>();
        Square originSquare = StringToSquare(gameState.getOriginSquareString());
        Board board = gameState.getBoard();
        Board tempBoard = CopyBoard(board);
        boolean pickedValidMove = false;
        switch (board.getPiece(originSquare.getRow(), originSquare.getCol())) {
            case ('P'):
            case ('p'):
                playerMoves = PawnMove(tempBoard, originSquare, gameState.getWhitePieces(), gameState.getBlackPieces(), gameState.getEnPassantSquareString());
                break;
            case ('R'):
            case ('r'):
                playerMoves = RookMove(tempBoard, originSquare, gameState.getWhitePieces(), gameState.getBlackPieces());
                break;
            case ('B'):
            case ('b'):
                playerMoves = BishopMove(tempBoard, originSquare, gameState.getWhitePieces(), gameState.getBlackPieces());
                break;
            case ('N'):
            case ('n'):
                playerMoves = KnightMove(tempBoard, originSquare, gameState.getWhitePieces(), gameState.getBlackPieces());
                break;
            case ('Q'):
            case ('q'):
                playerMoves = QueenMove(tempBoard, originSquare, gameState.getWhitePieces(), gameState.getBlackPieces());
                break;
            case ('K'):
            case ('k'):
                playerMoves = KingMove(tempBoard, originSquare, gameState.getWhitePieces(), gameState.getBlackPieces(), gameState.getA1Castling(), gameState.getH1Castling(), gameState.getA8Castling(), gameState.getH8Castling());
                break;
        }
        //Once we get the moves the piece can make, ask the user to pick one of the moves provided
        //Print out all the moves for the user

        //Highlight moves on the board
        for (String move : playerMoves) {
            //Handle castling edge cases
            if (move.equals("O-O")) {
                if (gameState.getWhiteMove()) {
                    gui.highlightSquare(StringToSquare("g1"));
                }
                else {
                    gui.highlightSquare(StringToSquare("g8"));
                }
            }
            else if (move.equals("O-O-O")) {
                if (gameState.getWhiteMove()) {
                    gui.highlightSquare(StringToSquare("c1"));
                }
                else {
                    gui.highlightSquare(StringToSquare("c8"));
                }
            }
            else {gui.highlightSquare(StringToSquare(move));}
        }
        //Get user to pick move
        Square destinationSquare = gui.getClickedSquare();
        //Check for replay button pressed
        if (destinationSquare.getRow() == -1 && destinationSquare.getCol() == -1) {
            gameState.setTurnCounter(-1);
            return gameState;
        }
        String destinationSquareString = SquareToString(destinationSquare);
        //Convert to castling notation if necessary
        //Only convert if player picked castling. Either: Playing white + Picked King + Boolean allows it + picked the right square
        if (gameState.getWhiteMove()) {
            if (board.getPiece(originSquare.getRow(), originSquare.getCol()) == 'K') {
                if (gameState.getA1Castling() && destinationSquareString.equals("c1")) {
                    destinationSquareString = "O-O-O";
                }
                else if (gameState.getH1Castling() && destinationSquareString.equals("g1")) {
                    destinationSquareString = "O-O";
                }
            }
        }
        else {
            if (board.getPiece(originSquare.getRow(), originSquare.getCol()) == 'k') {
                if (gameState.getA8Castling() && destinationSquareString.equals("c8")) {
                    destinationSquareString = "O-O-O";
                }
                else if (gameState.getH8Castling() && destinationSquareString.equals("g8")) {
                    destinationSquareString = "O-O";
                }
            }
        }
        //If user didn't pick one of the available moves, make them pick a square again to select a piece to move
        if (playerMoves.size() == 0) {
            gameState.setDestinationSquareString(null);
        }
        for (String move : playerMoves) {
            if (destinationSquareString.equalsIgnoreCase(move)) {
                gameState.setDestinationSquareString(destinationSquareString);
                break;
            }
            else {gameState.setDestinationSquareString(null);}
        }
        return gameState;
    }
    public static GameState HandleCastling(GameState gameState) {
        //If player picked to castle
        //fakeDestinationSquare used later for checking check
        Board board = gameState.getBoard();
        ArrayList<String> whitePieces = gameState.getWhitePieces();
        ArrayList<String> blackPieces = gameState.getBlackPieces();
        ArrayList<String> newWhitePieces = new ArrayList<>();
        ArrayList<String> newBlackPieces = new ArrayList<>();
        String destinationSquareString = gameState.getDestinationSquareString();
        //If white to move
        if (gameState.getWhiteMove()) {
            //Copy black pieces
            newBlackPieces.addAll(blackPieces);
            gameState.setA1Castling(false);
            gameState.setH1Castling(false);
            boolean kingsideCaslting = false;
            //Determine castling side
            if (destinationSquareString.equals("O-O")) kingsideCaslting = true;
            int pieceIndex = 0;
            //If castling short
            if (kingsideCaslting) {
                //Find add in all the pieces to newWhitePieces apart from king and short rook
                for (String piece : whitePieces) {
                    if (!piece.equals("e1") && !piece.equals("h1")) newWhitePieces.add(whitePieces.get(pieceIndex));
                    pieceIndex++;
                }
                //Perform the castling on the board
                board.setPiece(0, 7, '.');
                board.setPiece(0, 6, 'K');
                board.setPiece(0, 5, 'R');
                board.setPiece(0, 4, '.');
                //Add in the new piece locations for king and short rook into newWHitePieces
                newWhitePieces.add("f1");
                newWhitePieces.add("g1");
            }
            //If castling long
            else {
                //Same thing. FInd all pieces apart from king and long rook, add them, perform move and add new ones
                for (String piece : whitePieces) {
                    if (!piece.equals("e1") && !piece.equals("a1")) newWhitePieces.add(whitePieces.get(pieceIndex));
                    pieceIndex++;
                }
                board.setPiece(0, 4, '.');
                board.setPiece(0, 2, 'K');
                board.setPiece(0, 3, 'R');
                board.setPiece(0, 1, '.');
                board.setPiece(0, 0, '.');
                newWhitePieces.add("c1");
                newWhitePieces.add("d1");
            }
        }
        else {
            //Same thing for when black playing
            newWhitePieces.addAll(whitePieces);
            gameState.setA8Castling(false);
            gameState.setH8Castling(false);
            boolean kingsideCaslting = false;
            if (destinationSquareString.equals("O-O")) kingsideCaslting = true;
            int pieceIndex = 0;
            if (kingsideCaslting) {
                for (String piece : blackPieces) {
                    if (!piece.equals("e8") && !piece.equals("h8")) newBlackPieces.add(blackPieces.get(pieceIndex));
                    pieceIndex++;
                }
                board.setPiece(7, 7, '.');
                board.setPiece(7, 6, 'k');
                board.setPiece(7, 5, 'r');
                board.setPiece(7, 4, '.');
                newBlackPieces.add("f8");
                newBlackPieces.add("g8");
            } else {
                for (String piece : blackPieces) {
                    if (!piece.equals("a8") && !piece.equals("e8")) newBlackPieces.add(blackPieces.get(pieceIndex));
                    pieceIndex++;
                }
                board.setPiece(7, 4, '.');
                board.setPiece(7, 2, 'k');
                board.setPiece(7, 3, 'r');
                board.setPiece(7, 1, '.');
                board.setPiece(7, 0, '.');
                newBlackPieces.add("c8");
                newBlackPieces.add("d8");
            }
        }
        gameState.setBoard(board);
        gameState.setWhitePieces(newWhitePieces);
        gameState.setBlackPieces(newBlackPieces);
        return gameState;
    }
    public static GameState UpdateBoard(GameState gameState) {
        String originSquareString = gameState.getOriginSquareString();
        Square originSquare = StringToSquare(originSquareString);
        String destinationSquareString = gameState.getDestinationSquareString();
        Square destinationSquare = StringToSquare(destinationSquareString);
        Board board = gameState.getBoard();
        //Update starting location as empty
        char pieceSymbol = gameState.getPieceSymbol();
        board.setPiece(originSquare.getRow(), originSquare.getCol(), '.');
        //Check if enPassant was chosen
        if ((destinationSquareString.equals(gameState.getEnPassantSquareString())) && (Character.toLowerCase(pieceSymbol) == 'p')) {
            //En passant was picked
            //If player is white, the pawn to en passant is 1 square down from the en passant square
            if (gameState.getWhiteMove()) {
                board.setPiece(destinationSquare.getRow() - 1, destinationSquare.getCol(), '.');
            }
            else {
                board.setPiece(destinationSquare.getRow()+1, destinationSquare.getCol(), '.');
            }
            board.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), pieceSymbol);
        }
        else {
            //Normal move was picked
            board.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), pieceSymbol);
        }
        gameState.setBoard(board);
        return gameState;
    }
    public static GameState UpdateEnPassantSquareString(GameState gameState) {
        Board board = gameState.getBoard();
        Square originSquare = StringToSquare(gameState.getOriginSquareString());
        Square destinationSquare = StringToSquare(gameState.getDestinationSquareString());
        char pieceSymbol = gameState.getPieceSymbol();

        //If a white piece moved from the second rank to the 4th
        if ((pieceSymbol == 'P') && (originSquare.getRow() == 1) && (destinationSquare.getRow() == 3)) gameState.setEnPassantSquareString(CoordinateToString(2, originSquare.getCol()));
        else if ((pieceSymbol == 'p') && (originSquare.getRow() == 6) && (destinationSquare.getRow() == 4)) gameState.setEnPassantSquareString(CoordinateToString(5, originSquare.getCol()));
        else gameState.setEnPassantSquareString(null);
        return gameState;
    }
    public static GameState UpdateCastlingRights(GameState gameState) {
        //Update castling rights
        Board board = gameState.getBoard();
        String originSquareString = gameState.getOriginSquareString();
        String destinationSquareString = gameState.getDestinationSquareString();
        char pieceSymbol = gameState.getPieceSymbol();
        if (pieceSymbol == 'K') { gameState.setA1Castling(false); gameState.setH1Castling(false); }
        else if (pieceSymbol == 'k') { gameState.setA8Castling(false); gameState.setH8Castling(false); }
        if (originSquareString.equals("a1")) gameState.setA1Castling(false);
        else if (originSquareString.equals("h1")) gameState.setH1Castling(false);
        else if (originSquareString.equals("a8")) gameState.setA8Castling(false);
        else if (originSquareString.equals("h8")) gameState.setH8Castling(false);
        if (destinationSquareString.equals("a1")) gameState.setA1Castling(false);
        else if (destinationSquareString.equals("h1")) gameState.setH1Castling(false);
        else if (destinationSquareString.equals("a8")) gameState.setA8Castling(false);
        else if (destinationSquareString.equals("h8")) gameState.setH8Castling(false);
        return gameState;
    }
    public static GameState UpdatePieceListOuter(GameState gameState) {
        ArrayList<String> whitePieces = gameState.getWhitePieces();
        ArrayList<String> blackPieces = gameState.getBlackPieces();
        String originSquareString = gameState.getOriginSquareString();
        String destinationSquareString = gameState.getDestinationSquareString();
        Square destinationSquare = StringToSquare(destinationSquareString);
        Board board = gameState.getBoard();
        char pieceSymbol = gameState.getPieceSymbol();
        //Find out if player is white
        if (gameState.getWhiteMove()) {
            gameState = UpdatePieceListInner(gameState, whitePieces, blackPieces, originSquareString, destinationSquareString, destinationSquare, pieceSymbol, 1, 'P', board);
        }
        else {
            gameState = UpdatePieceListInner(gameState, blackPieces, whitePieces, originSquareString, destinationSquareString, destinationSquare, pieceSymbol, -1, 'p', board);
        }
        return gameState;
    }
    public static GameState UpdatePieceListInner(GameState gameState, ArrayList<String> attPieces, ArrayList<String> defPieces, String originSquareString, String destinationSquareString, Square destinationSquare, char pieceSymbol, int number, char pieceSymbolComparison, Board board) {
        ArrayList<String> newAttPieces = new ArrayList<>();
        ArrayList<String> newDefPieces = new ArrayList<>();
        //Now determine if enPassant was picked
        if ((destinationSquareString.equals(gameState.getEnPassantSquareString())) && (pieceSymbol == pieceSymbolComparison)) {
            //En passant was picked
            //Updating defending pieces
            String squareOfEnPassantPawnString = CoordinateToString(destinationSquare.getRow()-number, destinationSquare.getCol());
            for (String defPiece : defPieces) {
                if (!defPiece.equals(squareOfEnPassantPawnString)) { newDefPieces.add(defPiece); }
            }
            gameState.setCaptureMade(true);
        }
        else {
            //Normal move was picked
            //Find if capture was made
            if (board.getPiece(destinationSquare.getRow(), destinationSquare.getCol()) == '.') {
                //No capture made. Defending pieces the same, attacking piece 1 change
                newDefPieces.addAll(defPieces);
                gameState.setCaptureMade(false);
            }
            else {
                //Add all apart from captured defending piece
                for (String defPiece : defPieces) {
                    if (!defPiece.equals(destinationSquareString)) { newDefPieces.add(defPiece); }
                }
                gameState.setCaptureMade(true);
            }
        }
        //Update attacking pieces
        for (String attPiece : attPieces) {
            if (!attPiece.equals(originSquareString)) { newAttPieces.add(attPiece); }
        }
        newAttPieces.add(destinationSquareString);
        if (gameState.getWhiteMove()) {
            gameState.setWhitePieces(newAttPieces);
            gameState.setBlackPieces(newDefPieces);
        }
        else {
            gameState.setWhitePieces(newDefPieces);
            gameState.setBlackPieces(newAttPieces);
        }
        return gameState;
    }
    public static GameState HandlePlayerPromotion(GameState gameState, GUI gui) throws InterruptedException {
        Board board = gameState.getBoard();
        Scanner input =  new Scanner(System.in);
        boolean correctSymbol = false;
        char pieceSymbol = gameState.getPieceSymbol();
        Square destinationSquare = StringToSquare(gameState.getDestinationSquareString());
        if ((pieceSymbol == 'P' && destinationSquare.getRow() == 7) || (pieceSymbol == 'p' && destinationSquare.getRow() == 0)) {
            char newPiece;
            do {
                newPiece = gui.getPromotionOption();
                if (newPiece == 'x') {
                    gameState.setTurnCounter(-1);
                    return gameState;
                }
                if (newPiece == 'Q' || newPiece == 'R' || newPiece == 'B' || newPiece == 'N') correctSymbol = true;
            } while (!correctSymbol);
            if (gameState.getPlayerIsWhite()) board.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), newPiece);
            else board.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), Character.toLowerCase(newPiece));
            gameState.setOtherPiecePromotionSymbol(newPiece);
        }
        gameState.setBoard(board);
        return gameState;
    }
    public static GameState AddToNotation(GameState gameState) {
        StringBuilder gameNotation = gameState.getGameNotation();
        //Add to chess notation
        char pieceSymbol = gameState.getPieceSymbol();
        switch (pieceSymbol) {
            case 'P':
            case 'p':
                if (gameState.getWhiteMove()) {
                    gameNotation.append((((gameState.getTurnCounter() - 1) / 2) + 1) + ": " + gameState.getOriginSquareString() + gameState.getDestinationSquareString());
                    if (gameState.getOtherPiecePromotionSymbol()!='X') {
                        gameNotation.append('=');
                        gameNotation.append(gameState.getOtherPiecePromotionSymbol());
                        gameState.setOtherPiecePromotionSymbol('X');
                    }
                    gameNotation.append(' ');
                }
                else {
                    gameNotation.append(gameState.getOriginSquareString() + gameState.getDestinationSquareString());
                    if (gameState.getOtherPiecePromotionSymbol()!='X') {
                        gameNotation.append('=');
                        gameNotation.append(gameState.getOtherPiecePromotionSymbol());
                        gameState.setOtherPiecePromotionSymbol('X');
                    }
                    gameNotation.append(' ');
                }
                break;
            case 'B':
            case 'b':
                if (gameState.getWhiteMove()) gameNotation.append((((gameState.getTurnCounter() - 1) / 2) + 1) + ": " + "B" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                else gameNotation.append("B" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                break;
            case 'N':
            case 'n':
                if (gameState.getWhiteMove()) gameNotation.append((((gameState.getTurnCounter() - 1) / 2) + 1) + ": " + "N" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                else gameNotation.append("N" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                break;
            case 'R':
            case 'r':
                if (gameState.getWhiteMove()) gameNotation.append((((gameState.getTurnCounter() - 1) / 2) + 1) + ": " + "R" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                else gameNotation.append("R" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                break;
            case 'Q':
            case 'q':
                if (gameState.getWhiteMove()) gameNotation.append((((gameState.getTurnCounter() - 1) / 2) + 1) + ": " + "Q" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                else gameNotation.append("Q" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                break;
            case 'K':
            case 'k':
                if (gameState.getWhiteMove()) {
                    if (!gameState.getDestinationSquareString().equals("O-O") && !gameState.getDestinationSquareString().equals("O-O-O")) {
                        gameNotation.append((((gameState.getTurnCounter() - 1) / 2) + 1) + ": " + "K" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                    }
                    else {
                        gameNotation.append((((gameState.getTurnCounter() - 1) / 2) + 1) + ": " + gameState.getDestinationSquareString() + " ");
                    }
                }
                else {
                    if (!gameState.getDestinationSquareString().equals("O-O") && !gameState.getDestinationSquareString().equals("O-O-O")) {
                        gameNotation.append("K" + gameState.getOriginSquareString() + gameState.getDestinationSquareString() + " ");
                    }
                    else {
                        gameNotation.append(gameState.getDestinationSquareString() + " ");
                    }
                }
                break;
        }
        gameState.setGameNotation(gameNotation);
        return gameState;
    }
    public static GameState Check50MoveRule(GameState gameState) {
        //50 move rule
        int moveCount100 = gameState.getMoveCount100();
        moveCount100++;
        StringBuilder gameNotation = gameState.getGameNotation();
        if (gameState.getCaptureMade()) moveCount100 = 0;
        else if (gameState.getPieceSymbol() == 'p' || gameState.getPieceSymbol() == 'P') moveCount100 = 0;
        if (moveCount100 >= 100) {
            gameNotation.append("1/2-1/2");
            gameState.setGameNotation(gameNotation);
            gameState.setMoveRule50(true);
        }
        gameState.setMoveCount100(moveCount100);
        return gameState;
    }
    public static GameState CheckOpponentMoves(GameState gameState) {
        StringBuilder gameNotation = gameState.getGameNotation();
        ArrayList<ArrayList<String>> opponentMoves = AllMoves(gameState.getBoard(), !gameState.getWhiteMove(), gameState.getWhitePieces(), gameState.getBlackPieces(), gameState.getEnPassantSquareString(), gameState.getA1Castling(), gameState.getH1Castling(), gameState.getA8Castling(), gameState.getH8Castling());
        boolean movesAvailable = false;
        for (ArrayList<String> moveList : opponentMoves) {
            if (moveList.size() > 1) {
                movesAvailable = true;
                break;
            }
        }
        if (movesAvailable) return gameState;
        else {
            if (gameState.getDestinationSquareString().equals("O-O")) {
                if (gameState.getWhiteMove()) {gameState.setDestinationSquareString("g1");}
                else {gameState.setDestinationSquareString("g8");}
            }
            else if (gameState.getDestinationSquareString().equals("O-O-O")) {
                if (gameState.getWhiteMove()) {gameState.setDestinationSquareString("c1");}
                else {gameState.setDestinationSquareString("c8");}
            }
            boolean checkmate = CheckIfCheckmate(gameState.getBoard(), gameState.getWhitePieces(), gameState.getBlackPieces(), StringToSquare(gameState.getDestinationSquareString()));
            if (checkmate) {
                gameNotation.delete(gameNotation.length() - 1, gameNotation.length());
                gameNotation.append("# ");
                if (gameState.getWhiteMove()) {gameNotation.append("1-0"); gameState.setWhiteWin(true);}
                else {gameNotation.append("0-1"); gameState.setBlackWin(true);}
            }
            else {
                gameNotation.append("1/2-1/2");
                gameState.setStalemate(true);
            }
            gameState.setGameNotation(gameNotation);
            return gameState;
        }
    }
    public static GameState HandleComputerPromotion(GameState gameState) {
        Random random = new Random();
        Board board = gameState.getBoard();
        char pieceSymbol = gameState.getPieceSymbol();
        Square destinationSquare = StringToSquare(gameState.getDestinationSquareString());
        if ((pieceSymbol == 'P' && destinationSquare.getRow() == 7) || (pieceSymbol == 'p' && destinationSquare.getRow() == 0)) {
            char[] pieceTypes = {'Q', 'R', 'B', 'N'};
            int randInt = random.nextInt(pieceTypes.length);
            pieceSymbol =  pieceTypes[randInt];
            if (!gameState.getPlayerIsWhite()) board.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), pieceSymbol);
            else board.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), Character.toLowerCase(pieceSymbol));
            gameState.setOtherPiecePromotionSymbol(pieceSymbol);
        }
        gameState.setBoard(board);
        return gameState;
    }
    public static GameState ComputerPicksMove(GameState gameState) {
        Board board = gameState.getBoard();
        boolean playerIsWhite = gameState.getPlayerIsWhite();
        ArrayList<String> whitePieces = gameState.getWhitePieces();
        ArrayList<String> blackPieces = gameState.getBlackPieces();
        String enPassantSquareString = gameState.getEnPassantSquareString();
        boolean a1Castling = gameState.getA1Castling();
        boolean h1Castling = gameState.getH1Castling();
        boolean a8Castling = gameState.getA8Castling();
        boolean h8Castling = gameState.getH8Castling();
        //Computer makes random moves. Get all the moves possible
        ArrayList<ArrayList<String>> allMoves =  AllMoves(board, !playerIsWhite, whitePieces, blackPieces, enPassantSquareString, a1Castling, h1Castling, a8Castling, h8Castling);
        //Get all move number (to be able to make random moves)
        int moveCount = 0;
        //Add length of list (-1 as 1st entry denotes origin square) to the count
        for (ArrayList<String> moveList : allMoves) if (moveList.size() >= 2) moveCount += moveList.size() - 1;
        Random random = new Random();
        int randomMove = random.nextInt(moveCount) + 1;
        //Now just cycle through each list, finding out what the move is
        int listNumber = 0;
        //For each list, subtract length from the count of random move. If it becomes negative, the move is in that list
        for (ArrayList<String> moveList : allMoves) {
            if ((moveList.size() - 1) >= randomMove) break;
            else {
                randomMove -= moveList.size() - 1;
                listNumber++;
            }
        }
        Square originSquare = StringToSquare(allMoves.get(listNumber).getFirst());
        //So the random move picked is in the 'listNumber' list, and is the nth move where n = randomMove + 1
        gameState.setOriginSquareString(allMoves.get(listNumber).getFirst());
        gameState.setDestinationSquareString(allMoves.get(listNumber).get(randomMove));
        gameState.setPieceSymbol(board.getPiece(originSquare.getRow(), originSquare.getCol()));
        return gameState;
    }
    public static GameState HandleModelPromotion(GameState gameState) {
        Board board = gameState.getBoard();
        char pieceSymbol = gameState.getPieceSymbol();
        Square destinationSquare = StringToSquare(gameState.getDestinationSquareString());
        if ((pieceSymbol == 'P' && destinationSquare.getRow() == 7) || (pieceSymbol == 'p' && destinationSquare.getRow() == 0)) {
            pieceSymbol = gameState.getOtherPiecePromotionSymbol();
            if (gameState.getWhiteMove()) board.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), pieceSymbol);
            else board.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), Character.toLowerCase(pieceSymbol));
            gameState.setOtherPiecePromotionSymbol(pieceSymbol);
        }
        gameState.setBoard(board);
        return gameState;
    }
    public static ArrayList<ModelEvaluation> ModelEvaluateNewPosition(Board board, boolean modelIsWhite, ArrayList<String> whitePieces, ArrayList<String> blackPieces, String enPassantSquareString, boolean a1Castling, boolean h1Castling, boolean a8Castling, boolean h8Castling, PlayingModel model, String originSquareString, String destinationSquareString) throws InterruptedException {
        final Square originSquare = StringToSquare(originSquareString);
        final char tempPieceSymbol = board.getPiece(originSquare.getRow(), originSquare.getCol());
        final Board tempBoard = CopyBoard(board);
        //If there are no moves for said list, should skip list
        //Code only executes on actual moves available
        final ArrayList<String> newWhitePieces = new ArrayList<>();
        final ArrayList<String> newBlackPieces = new ArrayList<>();
        ArrayList<ModelEvaluation> positionValues = new ArrayList<>();
        if (destinationSquareString.equals("O-O") || destinationSquareString.equals("O-O-O")) {
            final boolean tempA1Castling;
            final boolean tempH1Castling;
            final boolean tempA8Castling;
            final boolean tempH8Castling;
            if (modelIsWhite) {
                newBlackPieces.addAll(blackPieces);
                tempA1Castling = false;
                tempH1Castling = false;
                tempA8Castling = a8Castling;
                tempH8Castling = h8Castling;
                final boolean tempKingsideCaslting = destinationSquareString.equals("O-O");
                int pieceIndex = 0;
                if (tempKingsideCaslting) {
                    for (String piece : whitePieces) {
                        if (!piece.equals("e1") && !piece.equals("h1")) newWhitePieces.add(whitePieces.get(pieceIndex));
                        pieceIndex++;
                    }
                    tempBoard.setPiece(0, 7, '.');
                    tempBoard.setPiece(0, 6, 'K');
                    tempBoard.setPiece(0, 5, 'R');
                    tempBoard.setPiece(0, 4, '.');
                    newWhitePieces.add("f1");
                    newWhitePieces.add("g1");
                } else {
                    for (String piece : whitePieces) {
                        if (!piece.equals("e1") && !piece.equals("a1")) newWhitePieces.add(whitePieces.get(pieceIndex));
                        pieceIndex++;
                    }
                    tempBoard.setPiece(0, 4, '.');
                    tempBoard.setPiece(0, 2, 'K');
                    tempBoard.setPiece(0, 3, 'R');
                    tempBoard.setPiece(0, 1, '.');
                    tempBoard.setPiece(0, 0, '.');
                    newWhitePieces.add("c1");
                    newWhitePieces.add("d1");
                }
            }
            else {
                newWhitePieces.addAll(whitePieces);
                tempA8Castling = false;
                tempH8Castling = false;
                tempA1Castling = a1Castling;
                tempH1Castling = h1Castling;
                boolean tempKingsideCaslting = false;
                if (destinationSquareString.equals("O-O")) tempKingsideCaslting = true;
                int pieceIndex = 0;
                if (tempKingsideCaslting) {
                    for (String piece : blackPieces) {
                        if (!piece.equals("e8") && !piece.equals("h8")) newBlackPieces.add(blackPieces.get(pieceIndex));
                        pieceIndex++;
                    }
                    tempBoard.setPiece(7, 7, '.');
                    tempBoard.setPiece(7, 6, 'k');
                    tempBoard.setPiece(7, 5, 'r');
                    tempBoard.setPiece(7, 4, '.');
                    newBlackPieces.add("f8");
                    newBlackPieces.add("g8");
                } else {
                    for (String piece : blackPieces) {
                        if (!piece.equals("a8") && !piece.equals("e8")) newBlackPieces.add(blackPieces.get(pieceIndex));
                        pieceIndex++;
                    }
                    tempBoard.setPiece(7, 4, '.');
                    tempBoard.setPiece(7, 2, 'k');
                    tempBoard.setPiece(7, 3, 'r');
                    tempBoard.setPiece(7, 1, '.');
                    tempBoard.setPiece(7, 0, '.');
                    newBlackPieces.add("c8");
                    newBlackPieces.add("d8");
                }
            }
            positionValues.add(CalculateScoreOfPosition(tempBoard, modelIsWhite, newWhitePieces, newBlackPieces, originSquareString, destinationSquareString, 'X', model, null, tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling));
            return positionValues;
        }
        //If non castling move picked
        else {
            newWhitePieces.addAll(whitePieces);
            newBlackPieces.addAll(blackPieces);
            Square destinationSquare = StringToSquare(destinationSquareString);
            //If white piece captured
            if (Character.isUpperCase(tempBoard.getPiece(destinationSquare.getRow(), destinationSquare.getCol()))) {
                newWhitePieces.remove(destinationSquareString);
            }
            //If black piece captured
            else if (Character.isLowerCase(tempBoard.getPiece(destinationSquare.getRow(), destinationSquare.getCol()))) {
                newBlackPieces.remove(destinationSquareString);
            }
            //Check for En passant captures
            if ((destinationSquareString.equals(enPassantSquareString) && (Character.toLowerCase(tempPieceSymbol) == 'p'))) {
                //En passant was picked
                //If player is white, the pawn to en passant is 1 square down from the en passant square
                if (modelIsWhite) {
                    tempBoard.setPiece(destinationSquare.getRow() - 1, destinationSquare.getCol(), '.');
                    newBlackPieces.remove(SquareToString(new Square(destinationSquare.getRow()-1, destinationSquare.getCol())));
                }
                else {
                    tempBoard.setPiece(destinationSquare.getRow()+1, destinationSquare.getCol(), '.');
                    newWhitePieces.remove(SquareToString(new Square(destinationSquare.getRow()+1, destinationSquare.getCol())));
                }
                tempBoard.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), tempPieceSymbol);
                tempBoard.setPiece(originSquare.getRow(), originSquare.getCol(), '.');
            }
            else {
                //Normal move was picked
                tempBoard.setPiece(originSquare.getRow(), originSquare.getCol(), '.');
                tempBoard.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), tempPieceSymbol);
            }
            //Update enPassantSquare
            String tempEnPassantSquareString;
            if (tempPieceSymbol == 'P' && originSquare.getRow() == 1 && destinationSquare.getRow() == 3)
                tempEnPassantSquareString = CoordinateToString(2, originSquare.getCol());
            else if (tempPieceSymbol == 'p' && originSquare.getRow() == 6 && destinationSquare.getRow() == 4)
                tempEnPassantSquareString = CoordinateToString(5, originSquare.getCol());
            else tempEnPassantSquareString = null;
            //Update castling rights
            boolean tempA1Castling = a1Castling;
            boolean tempH1Castling = h1Castling;
            boolean tempA8Castling = a8Castling;
            boolean tempH8Castling = h8Castling;
            if (tempPieceSymbol == 'K') {
                tempA1Castling = false;
                tempH1Castling = false;
            }
            else if (tempPieceSymbol == 'k') {
                tempA8Castling = false;
                tempH8Castling = false;
            }
            if (originSquare.getRow() == 0 && originSquare.getCol() == 0) tempA1Castling = false;
            else if (originSquare.getRow() == 0 && originSquare.getCol() == 7) tempH1Castling = false;
            else if (originSquare.getRow() == 7 && originSquare.getCol() == 0) tempA8Castling = false;
            else if (originSquare.getRow() == 7 && originSquare.getCol() == 7) tempH8Castling = false;
            if (destinationSquareString.equals("a1")) tempA1Castling = false;
            else if (destinationSquareString.equals("h1")) tempH1Castling = false;
            else if (destinationSquareString.equals("a8")) tempA8Castling = false;
            else if (destinationSquareString.equals("h8")) tempH8Castling = false;
            //Update newWhitePieces + newBlackPieces
            int pieceCount = 0;
            if (!modelIsWhite) {
                for (String piece : newBlackPieces) {
                    if (piece.equals(originSquareString)) break;
                    else pieceCount++;
                }
                newBlackPieces.remove(pieceCount);
                newBlackPieces.add(destinationSquareString);
            }
            else {
                for (String piece : newWhitePieces) {
                    if (piece.equals(originSquareString)) break;
                    else pieceCount++;
                }
                newWhitePieces.remove(pieceCount);
                newWhitePieces.add(destinationSquareString);
            }
            //Handle Promotion
            if ((tempPieceSymbol == 'P' && destinationSquare.getRow() == 7) || (tempPieceSymbol == 'p' && destinationSquare.getRow() == 0)) {
                char[] promotionOptions = {'Q', 'R', 'B', 'N'};
                for (char piece : promotionOptions) {
                    Board tempTempBoard = CopyBoard(tempBoard);
                    if (modelIsWhite) tempTempBoard.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), piece);
                    else tempTempBoard.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), Character.toLowerCase(piece));
                    positionValues.add(CalculateScoreOfPosition(tempTempBoard, modelIsWhite, newWhitePieces, newBlackPieces, originSquareString, destinationSquareString, piece, model, tempEnPassantSquareString, tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling));
                }
                return positionValues;
            }
            positionValues.add(CalculateScoreOfPosition(tempBoard, modelIsWhite, newWhitePieces, newBlackPieces, originSquareString, destinationSquareString, 'X', model, tempEnPassantSquareString, tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling));
            return positionValues;
        }
    }
    public static GameState ModelPicksMoveWithMultiThreading(GameState gameState, PlayingModel model) {
        Board board = gameState.getBoard();
        //Get the position values of all possible next moves
        ArrayList<ModelEvaluation> positionValues = CreatePositionValuesParallel(gameState, model);
        //Model needs to pick a move to play based on the evaluation. Using Softmax
        Random random = new Random();
        double temperature = 10;
        double best = Double.NEGATIVE_INFINITY;
        for (ModelEvaluation e : positionValues) best = Math.max(best, e.getScore());
        double[] weights = new double[positionValues.size()];
        double total = 0;
        for (int i = 0; i < weights.length; i++) {
            weights[i] = Math.exp((positionValues.get(i).getScore() - best) / temperature);
            total += weights[i];
        }
        double r = random.nextDouble() * total;
        int moveIndex = 0;
        while (moveIndex < weights.length - 1 && r > weights[moveIndex]) {
            r -= weights[moveIndex];
            moveIndex++;
        }
        //The move chosen is the positionValue at position moveIndex in positionValues
        Square originSquare = StringToSquare(positionValues.get(moveIndex).getOriginSquare());
        gameState.setOriginSquareString(positionValues.get(moveIndex).getOriginSquare());
        gameState.setPieceSymbol(board.getPiece(originSquare.getRow(), originSquare.getCol()));
        gameState.setDestinationSquareString(positionValues.get(moveIndex).getDestinationSquare());
        gameState.setOtherPiecePromotionSymbol(positionValues.get(moveIndex).getPiecePromotionSymbol());
        return gameState;
    }
    public static ArrayList<ModelEvaluation> CreatePositionValuesParallel(GameState gameState, PlayingModel model) {
        List<Callable<ArrayList<ModelEvaluation>>> cards = new ArrayList<>();
        //Get all the required variables
        Board board = gameState.getBoard();
        boolean modelIsWhite = gameState.getWhiteMove();
        String enPassantSquare = gameState.getEnPassantSquareString();
        ArrayList<String> whitePieces = gameState.getWhitePieces();
        ArrayList<String> blackPieces = gameState.getBlackPieces();
        boolean a1Castling = gameState.getA1Castling();
        boolean h1Castling = gameState.getH1Castling();
        boolean a8Castling = gameState.getA8Castling();
        boolean h8Castling = gameState.getH8Castling();
        ArrayList<ModelEvaluation> positionValues = new ArrayList<>();
        //Model needs to evaluate all next possible positions using the evaluation metrics, and pick position with highest score
        //To get all possible next positions, we first get all the moves possible
        ArrayList<ArrayList<String>> allMoves =  AllMoves(board, modelIsWhite, whitePieces, blackPieces, enPassantSquare, a1Castling, h1Castling, a8Castling, h8Castling);
        //Now, for each possible move, we need to create a new board, simulate that move, and work out the corresponding model value
        for (ArrayList<String> moveList : allMoves) {
            for (int i = 1; i < moveList.size(); i++) {
                final String originSquareString = moveList.getFirst();
                final String destinationSquareString = moveList.get(i);
                cards.add(() -> ModelEvaluateNewPosition(board, modelIsWhite, whitePieces, blackPieces, enPassantSquare, a1Castling, h1Castling, a8Castling, h8Castling, model, originSquareString, destinationSquareString));
            }
        }
        try {
            List<Future<ArrayList<ModelEvaluation>>> slips = threadPool.invokeAll(cards);
            for (Future<ArrayList<ModelEvaluation>> slip : slips) {
                positionValues.addAll(slip.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            throw new RuntimeException(e);
        }
        return positionValues;
    }
    public static ArrayList<TreeNode> CreateEnemyMovesFromNode(TreeNode node, String parentHash) {
        ArrayList<String> whitePieces = node.getWhitePieces();
        ArrayList<String> blackPieces = node.getBlackPieces();
        boolean a1Castling = node.getA1Castling();
        boolean h1Castling = node.getH1Castling();
        boolean a8Castling = node.getA8Castling();
        boolean h8Castling = node.getH8Castling();
        boolean moverIsWhite = !node.getWhiteMove();
        String enPassantSquareString = node.getEnPassantSquareString();
        //Get all the moves from the specific noce
        ArrayList<ArrayList<String>> opponentMovesFromNode = AllMoves(node.getBoard(), moverIsWhite, node.getWhitePieces(), node.getBlackPieces(), node.getEnPassantSquareString(), node.getA1Castling(), node.getH1Castling(), node.getA8Castling(), node.getH8Castling());
        ArrayList<TreeNode> nodeChildren = new ArrayList<>();
        //Assign children of node to list
        for (ArrayList<String> moveList: opponentMovesFromNode) {
            for  (int i = 1; i < moveList.size(); i++) {
                int tempMoveCount100 = node.getMoveCount100();
                boolean resetMoveCount = false;
                Board tempBoard = CopyBoard(node.getBoard());
                //Simulate move on board
                String originSquareString = moveList.getFirst();
                String destinationSquareString = moveList.get(i);
                //Update board & piece lists
                Square originSquare = StringToSquare(originSquareString);
                char tempPieceSymbol = tempBoard.getPiece(originSquare.getRow(), originSquare.getCol());
                ArrayList<String> newWhitePieces = new ArrayList<>();
                ArrayList<String> newBlackPieces = new ArrayList<>();
                if (destinationSquareString.equals("O-O") || destinationSquareString.equals("O-O-O")) {
                    boolean tempA1Castling;
                    boolean tempH1Castling;
                    boolean tempA8Castling;
                    boolean tempH8Castling;
                    if (moverIsWhite) {
                        newBlackPieces.addAll(blackPieces);
                        tempA1Castling = false;
                        tempH1Castling = false;
                        tempA8Castling = a8Castling;
                        tempH8Castling = h8Castling;
                        final boolean tempKingsideCaslting = destinationSquareString.equals("O-O");
                        int pieceIndex = 0;
                        if (tempKingsideCaslting) {
                            for (String piece : whitePieces) {
                                if (!piece.equals("e1") && !piece.equals("h1")) newWhitePieces.add(whitePieces.get(pieceIndex));
                                pieceIndex++;
                            }
                            tempBoard.setPiece(0, 7, '.');
                            tempBoard.setPiece(0, 6, 'K');
                            tempBoard.setPiece(0, 5, 'R');
                            tempBoard.setPiece(0, 4, '.');
                            newWhitePieces.add("f1");
                            newWhitePieces.add("g1");
                        } else {
                            for (String piece : whitePieces) {
                                if (!piece.equals("e1") && !piece.equals("a1")) newWhitePieces.add(whitePieces.get(pieceIndex));
                                pieceIndex++;
                            }
                            tempBoard.setPiece(0, 4, '.');
                            tempBoard.setPiece(0, 2, 'K');
                            tempBoard.setPiece(0, 3, 'R');
                            tempBoard.setPiece(0, 1, '.');
                            tempBoard.setPiece(0, 0, '.');
                            newWhitePieces.add("c1");
                            newWhitePieces.add("d1");
                        }
                    }
                    else {
                        newWhitePieces.addAll(whitePieces);
                        tempA8Castling = false;
                        tempH8Castling = false;
                        tempA1Castling = a1Castling;
                        tempH1Castling = h1Castling;
                        boolean tempKingsideCaslting = false;
                        if (destinationSquareString.equals("O-O")) tempKingsideCaslting = true;
                        int pieceIndex = 0;
                        if (tempKingsideCaslting) {
                            for (String piece : blackPieces) {
                                if (!piece.equals("e8") && !piece.equals("h8")) newBlackPieces.add(blackPieces.get(pieceIndex));
                                pieceIndex++;
                            }
                            tempBoard.setPiece(7, 7, '.');
                            tempBoard.setPiece(7, 6, 'k');
                            tempBoard.setPiece(7, 5, 'r');
                            tempBoard.setPiece(7, 4, '.');
                            newBlackPieces.add("f8");
                            newBlackPieces.add("g8");
                        } else {
                            for (String piece : blackPieces) {
                                if (!piece.equals("a8") && !piece.equals("e8")) newBlackPieces.add(blackPieces.get(pieceIndex));
                                pieceIndex++;
                            }
                            tempBoard.setPiece(7, 4, '.');
                            tempBoard.setPiece(7, 2, 'k');
                            tempBoard.setPiece(7, 3, 'r');
                            tempBoard.setPiece(7, 1, '.');
                            tempBoard.setPiece(7, 0, '.');
                            newBlackPieces.add("c8");
                            newBlackPieces.add("d8");
                        }
                    }
                    nodeChildren.add(withMove(new TreeNode(tempBoard, null, newWhitePieces, newBlackPieces, tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling, tempMoveCount100+1, moverIsWhite, GetHashString(tempBoard, null, tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling, !moverIsWhite), parentHash, new ArrayList<>(), 0), originSquareString, destinationSquareString, '-'));
                }
                //If non castling move picked
                else {
                    newWhitePieces.addAll(whitePieces);
                    newBlackPieces.addAll(blackPieces);
                    Square destinationSquare = StringToSquare(destinationSquareString);
                    //If a pawn got moved reset tempMoveCount100
                    if (Character.toLowerCase(tempBoard.getPiece(originSquare.getRow(), originSquare.getCol())) == 'p') {resetMoveCount = true;}
                    //If white piece captured
                    if (Character.isUpperCase(tempBoard.getPiece(destinationSquare.getRow(), destinationSquare.getCol()))) {
                        newWhitePieces.remove(destinationSquareString);
                        resetMoveCount = true;
                    }
                    //If black piece captured
                    else if (Character.isLowerCase(tempBoard.getPiece(destinationSquare.getRow(), destinationSquare.getCol()))) {
                        newBlackPieces.remove(destinationSquareString);
                        resetMoveCount = true;
                    }
                    //Check for En passant captures
                    if ((destinationSquareString.equals(enPassantSquareString) && (Character.toLowerCase(tempPieceSymbol) == 'p'))) {
                        //En passant was picked
                        //If player is white, the pawn to en passant is 1 square down from the en passant square
                        if (moverIsWhite) {
                            tempBoard.setPiece(destinationSquare.getRow() - 1, destinationSquare.getCol(), '.');
                            newBlackPieces.remove(SquareToString(new Square(destinationSquare.getRow()-1, destinationSquare.getCol())));
                        }
                        else {
                            tempBoard.setPiece(destinationSquare.getRow()+1, destinationSquare.getCol(), '.');
                            newWhitePieces.remove(SquareToString(new Square(destinationSquare.getRow()+1, destinationSquare.getCol())));
                        }
                        tempBoard.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), tempPieceSymbol);
                        tempBoard.setPiece(originSquare.getRow(), originSquare.getCol(), '.');
                        resetMoveCount = true;
                    }
                    else {
                        //Normal move was picked
                        tempBoard.setPiece(originSquare.getRow(), originSquare.getCol(), '.');
                        tempBoard.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), tempPieceSymbol);
                    }
                    //Update enPassantSquare
                    String tempEnPassantSquareString;
                    if (tempPieceSymbol == 'P' && originSquare.getRow() == 1 && destinationSquare.getRow() == 3)
                        tempEnPassantSquareString = CoordinateToString(2, originSquare.getCol());
                    else if (tempPieceSymbol == 'p' && originSquare.getRow() == 6 && destinationSquare.getRow() == 4)
                        tempEnPassantSquareString = CoordinateToString(5, originSquare.getCol());
                    else tempEnPassantSquareString = null;
                    //Update castling rights
                    boolean tempA1Castling = a1Castling;
                    boolean tempH1Castling = h1Castling;
                    boolean tempA8Castling = a8Castling;
                    boolean tempH8Castling = h8Castling;
                    if (tempPieceSymbol == 'K') {
                        tempA1Castling = false;
                        tempH1Castling = false;
                    }
                    else if (tempPieceSymbol == 'k') {
                        tempA8Castling = false;
                        tempH8Castling = false;
                    }
                    if (originSquare.getRow() == 0 && originSquare.getCol() == 0) tempA1Castling = false;
                    else if (originSquare.getRow() == 0 && originSquare.getCol() == 7) tempH1Castling = false;
                    else if (originSquare.getRow() == 7 && originSquare.getCol() == 0) tempA8Castling = false;
                    else if (originSquare.getRow() == 7 && originSquare.getCol() == 7) tempH8Castling = false;
                    if (destinationSquareString.equals("a1")) tempA1Castling = false;
                    else if (destinationSquareString.equals("h1")) tempH1Castling = false;
                    else if (destinationSquareString.equals("a8")) tempA8Castling = false;
                    else if (destinationSquareString.equals("h8")) tempH8Castling = false;
                    //Update newWhitePieces + newBlackPieces
                    int pieceCount = 0;
                    if (!moverIsWhite) {
                        for (String piece : newBlackPieces) {
                            if (piece.equals(originSquareString)) break;
                            else pieceCount++;
                        }
                        newBlackPieces.remove(pieceCount);
                        newBlackPieces.add(destinationSquareString);
                    }
                    else {
                        for (String piece : newWhitePieces) {
                            if (piece.equals(originSquareString)) break;
                            else pieceCount++;
                        }
                        newWhitePieces.remove(pieceCount);
                        newWhitePieces.add(destinationSquareString);
                    }
                    if (resetMoveCount) {tempMoveCount100 = 0;}
                    else {tempMoveCount100++;}
                    //Handle Promotion
                    if ((tempPieceSymbol == 'P' && destinationSquare.getRow() == 7) || (tempPieceSymbol == 'p' && destinationSquare.getRow() == 0)) {
                        char[] promotionOptions = {'Q', 'R', 'B', 'N'};
                        for (char piece : promotionOptions) {
                            Board tempTempBoard = CopyBoard(tempBoard);
                            if (moverIsWhite) tempTempBoard.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), piece);
                            else tempTempBoard.setPiece(destinationSquare.getRow(), destinationSquare.getCol(), Character.toLowerCase(piece));
                            nodeChildren.add(withMove(new TreeNode(tempTempBoard, tempEnPassantSquareString, new ArrayList<>(newWhitePieces), new ArrayList<>(newBlackPieces), tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling, tempMoveCount100, moverIsWhite, GetHashString(tempTempBoard, tempEnPassantSquareString, tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling, !moverIsWhite), parentHash, new ArrayList<>(), 0), originSquareString, destinationSquareString, piece));
                        }
                    }
                    else {
                        nodeChildren.add(withMove(new TreeNode(tempBoard, tempEnPassantSquareString, newWhitePieces, newBlackPieces, tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling, tempMoveCount100, moverIsWhite, GetHashString(tempBoard, tempEnPassantSquareString, tempA1Castling, tempH1Castling, tempA8Castling, tempH8Castling, !moverIsWhite), parentHash, new ArrayList<>(), 0), originSquareString, destinationSquareString, '-'));
                    }
                }
            }
        }
        //By now a node has all it's possible next moves stored in nodeChildren.
        //Create a tree
        return nodeChildren;
    }

//    public static ArrayList<ArrayList<HashMap<String,Tree>>> DFS(TreeNode node, ArrayList<ArrayList<HashMap<String,Tree>>> tree , int targetDepth) {
//        //Assume that the node is the base of the tree
//
//        //Building the tree
//        HashMap<String, Tree> opponentMoves = CreateEnemyMovesFromNode(node, node.getHashedPosition());
//
//
//        return tree;
//    }

    public static String GetHashString(Board board, String enPassantSquareString, boolean a1Castling, boolean h1Castling, boolean a8Castling, boolean h8Castling, boolean whiteMovesNext) {
        //Get required variables
        StringBuilder stringBuilder = new StringBuilder();
        //Get the board position currently
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                stringBuilder.append(board.getPiece(row, col));
            }
        }
        if (a1Castling) stringBuilder.append("1");
        else stringBuilder.append("0");
        if (h1Castling) stringBuilder.append("1");
        else stringBuilder.append("0");
        if (a8Castling) stringBuilder.append("1");
        else stringBuilder.append("0");
        if (h8Castling) stringBuilder.append("1");
        else stringBuilder.append("0");
        if (whiteMovesNext) stringBuilder.append("1");
        else stringBuilder.append("0");
        stringBuilder.append(Objects.requireNonNullElse(enPassantSquareString, "null"));
        return stringBuilder.toString();
    }
    public static PlayingModel InitiateModel(PlayingModel model, boolean bestReader) {
        String filename = "BestModel.txt";
        if (!bestReader) {filename = "CurrentModel.txt";}
        try (BufferedReader reader = new BufferedReader(new FileReader(filename))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] splitLine = line.split(" ");
                switch (splitLine[0]) {
                    case "QueenActivity":
                        model.setQueenActivity(Double.parseDouble(splitLine[1]));
                        break;
                    case "RookActivity":
                        model.setRookActivity(Double.parseDouble(splitLine[1]));
                        break;
                    case "PointsSurroundingKing":
                        model.setPointsSurroundingKing(Double.parseDouble(splitLine[1]));
                        break;
                    case "Checkmate":
                        model.setCheckmate(Double.parseDouble(splitLine[1]));
                        break;
                    case "QueenActivityAdvantage":
                        model.setQueenActivityAdvantage(Double.parseDouble(splitLine[1]));
                        break;
                    case "RookActivityAdvantage":
                        model.setRookActivityAdvantage(Double.parseDouble(splitLine[1]));
                        break;
                    case "PointsSurroundingKingAdvantage":
                        model.setPointsSurroundingKingAdvantage(Double.parseDouble(splitLine[1]));
                        break;
                    case "MaterialAdvantage":
                        model.setMaterialAdvantage(Double.parseDouble(splitLine[1]));
                        break;
                }
            }
        } catch (IOException e) {
            System.err.println("Error reading model file");
        }
        return model;
    }
    public static ModelEvaluation CalculateScoreOfPosition(Board board, boolean modelIsWhite, ArrayList<String> whitePieces, ArrayList<String> blackPieces, String originSquareString, String destinationSquareString, char piecePromotionSymbol, PlayingModel model, String enPassantSquareString, boolean a1Castling, boolean h1Castling, boolean a8Castling, boolean h8Castling) throws InterruptedException {
        //Calculate the score of the position
        double variablePositionScore = EvaluateVariablesOfPosition(board, modelIsWhite, whitePieces, blackPieces, model, enPassantSquareString, a1Castling, h1Castling, a8Castling, h8Castling);
        double checkmateScore = CalculateCheckmate(board, modelIsWhite, whitePieces, blackPieces, enPassantSquareString, a1Castling, h1Castling, a8Castling, h8Castling, destinationSquareString);
        //Calculate score for position
        double score = (variablePositionScore + (model.getCheckmate()*checkmateScore));
        ModelEvaluation positionValue = new ModelEvaluation(originSquareString, destinationSquareString, score, piecePromotionSymbol);
        return positionValue;
    }
    public static double EvaluateVariablesOfPosition(Board board, boolean modelIsWhite, ArrayList<String> whitePieces, ArrayList<String> blackPieces, PlayingModel model, String enPassantSquareString, boolean a1Castling, boolean h1Castling, boolean a8Castling, boolean h8Castling) {
        double queenActivity = CalculateQueenActivity(board, modelIsWhite, whitePieces, blackPieces);
        double enemyQueenActivity = CalculateQueenActivity(board, !modelIsWhite, whitePieces, blackPieces);
        double rookActivity = CalculateRookActivity(board, modelIsWhite, whitePieces, blackPieces);
        double enemyRookActivity = CalculateRookActivity(board, !modelIsWhite, whitePieces, blackPieces);
        double pointsSurroundingKing = CalculatePointsSurroundingKing(board, modelIsWhite, whitePieces, blackPieces);
        double enemyPointsSurroundingKing = CalculatePointsSurroundingKing(board, !modelIsWhite, whitePieces, blackPieces);
        double material = CalculateMaterial(board, modelIsWhite, whitePieces, blackPieces);
        double enemyMaterial = CalculateMaterial(board, !modelIsWhite, whitePieces, blackPieces);

        double queenActivityAdvantageScore = queenActivity - enemyQueenActivity;
        double rookActivityAdvantageScore = rookActivity - enemyRookActivity;
        double pointsSurroundingKingAdvantageScore = pointsSurroundingKing - enemyPointsSurroundingKing;
        double materialAdvantage = material - enemyMaterial;

        return (model.getQueenActivity() * queenActivity)
                + (model.getRookActivity() * rookActivity)
                + (model.getPointsSurroundingKing() * pointsSurroundingKing)
                + (model.getQueenActivityAdvantage() * queenActivityAdvantageScore)
                + (model.getRookActivityAdvantage() * rookActivityAdvantageScore)
                + (model.getPointsSurroundingKingAdvantage() * pointsSurroundingKingAdvantageScore)
                + (model.getMaterialAdvantage() * materialAdvantage);
    }
    public static double CalculateQueenActivity(Board board, boolean modelIsWhite, ArrayList<String> whitePieces, ArrayList<String> blackPieces) {
        //Find square that queen is on. Add to move total. Return total
        int score = 0;
        if (modelIsWhite) {
            for (String piece : whitePieces) {
                Square queenSquare = StringToSquare(piece);
                if (board.getPiece(queenSquare.getRow(), queenSquare.getCol()) == 'Q') {score += QueenAttacks(board, piece).size();}
            }
        }
        else {
            for (String piece : blackPieces) {
                Square queenSquare = StringToSquare(piece);
                if (board.getPiece(queenSquare.getRow(), queenSquare.getCol()) == 'q') {score += QueenAttacks(board, piece).size();}
            }
        }
        return score;
    }
    public static double CalculateRookActivity(Board board, boolean modelIsWhite, ArrayList<String> whitePieces, ArrayList<String> blackPieces) {
        //Same for rooks
        int score = 0;
        if (modelIsWhite) {
            for (String piece : whitePieces) {
                Square rookSquare = StringToSquare(piece);
                if (board.getPiece(rookSquare.getRow(), rookSquare.getCol()) == 'R') {score += RookAttacks(board, piece).size();}
            }
        }
        else {
            for (String piece : blackPieces) {
                Square rookSquare = StringToSquare(piece);
                if (board.getPiece(rookSquare.getRow(), rookSquare.getCol()) == 'r') {score += RookAttacks(board, piece).size();}
            }
        }
        return score;
    }
    public static double CalculatePointsSurroundingKing(Board board, boolean modelIsWhite, ArrayList<String> whitePieces, ArrayList<String> blackPieces) {
        int score = 0;
        String kingSquareString = "null";
        Square kingSquare = new Square(0, 0);
        if (modelIsWhite) {
            for (String piece : whitePieces) {
                kingSquare = StringToSquare(piece);
                if (board.getPiece(kingSquare.getRow(), kingSquare.getCol()) == 'K') {kingSquareString = piece; break;}
            }
        }
        else {
            for  (String piece : blackPieces) {
                kingSquare = StringToSquare(piece);
                if (board.getPiece(kingSquare.getRow(), kingSquare.getCol()) == 'k') {kingSquareString = piece; break;}            }
        }
        //Now we have the square the king is on. We need to get surrounding squares
        ArrayList<String> adjacent = new ArrayList<>();
        Integer[][] offsets = {{1,-1}, {1, 0}, {1, 1} , {0, -1}, {0,1}, {-1, -1}, {-1, 0} , {-1, 1}};
        for (Integer[] offset : offsets) {
            //Get new square
            int newRow = kingSquare.getRow() + offset[0];
            int newCol = kingSquare.getCol() + offset[1];
            //Check within bounds of board
            if (newRow >= 0 && newRow < 8 && newCol >= 0 && newCol < 8) {
                //Check square contains a friendly piece
                if (modelIsWhite) {
                    if (Character.isUpperCase(board.getPiece(newRow, newCol))) {
                        switch (board.getPiece(newRow, newCol)) {
                            case 'P':
                                score++;
                                break;
                            case 'R':
                                score += 5;
                                break;
                            case 'N':
                            case 'B':
                                score += 3;
                                break;
                            case 'Q':
                                score += 9;
                                break;
                            default:
                        }
                    }
                }
                else {
                    if (Character.isLowerCase(board.getPiece(newRow, newCol))) {
                        switch (board.getPiece(newRow, newCol)) {
                            case 'p':
                                score++;
                                break;
                            case 'r':
                                score += 5;
                                break;
                            case 'n':
                            case 'b':
                                score += 3;
                                break;
                            case 'q':
                                score += 9;
                                break;
                            default:
                        }
                    }
                }
            }
        }
        return score;
    }
    public static double CalculateCheckmate(Board board, boolean modelIsWhite, ArrayList<String> whitePieces, ArrayList<String> blackPieces, String enPassantSquareString, boolean a1Castling, boolean h1Castling, boolean a8Castling, boolean h8Castling, String destinationSquareString) {
        ArrayList<ArrayList<String>> opponentMoves = AllMoves(board, !modelIsWhite, whitePieces, blackPieces, enPassantSquareString, a1Castling, h1Castling, a8Castling, h8Castling);
        boolean movesAvailable = false;
        for (ArrayList<String> moveList : opponentMoves) {
            if (moveList.size() > 1) {
                movesAvailable = true;
                break;
            }
        }
        if (movesAvailable) return 0;
        else {
            if (destinationSquareString.equals("O-O")) {
                if (modelIsWhite) {destinationSquareString = "g1";}
                else {destinationSquareString = "g8";}
            }
            else if (destinationSquareString.equals("O-O-O")) {
                if (modelIsWhite) {destinationSquareString = "c1";}
                else {destinationSquareString = "c8";}
            }
            boolean checkmate = CheckIfCheckmate(board, whitePieces, blackPieces, StringToSquare(destinationSquareString));
            if (checkmate) {return 1;}
            else {return 0;}
        }
    }
    public static double CalculateMaterial(Board board, boolean modelIsWhite, ArrayList<String> whitePieces, ArrayList<String> blackPieces) {
        ArrayList<String> pieceList = whitePieces;
        if (!modelIsWhite) {pieceList = blackPieces;}
        double total = 0;
        for (String piece : pieceList) {
            Square square = StringToSquare(piece);
            switch (Character.toLowerCase(board.getPiece(square.getRow(), square.getCol()))) {
                case 'p': total += 1; break;
                case 'n':
                case 'b': total += 3; break;
                case 'r': total += 5; break;
                case 'q': total += 9; break;
                default: break;
            }
        }
        return total;
    }





    public static long CountNodes(TreeNode node, int depth) {
        if (depth == 0) return 1;
        ArrayList<TreeNode> children = CreateEnemyMovesFromNode(node, node.getHashedPosition());
        if (depth == 1) return children.size();
        long total = 0;
        for (TreeNode child : children) {
            total += CountNodes(child, depth - 1);
        }
        return total;
    }



    public static void FENChecks() {
        String[] FENStrings = {"rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
                "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
                "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
                "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"};
        // Per-depth counts (not cumulative)
        long[][] FENCounts = {{20, 400, 8902},
                {14, 191, 2812},
                {6, 264, 9467},
                {44, 1486, 62379},
                {48, 2039, 97862}};

        for (int i = 0; i < FENStrings.length; i++) {
            GameState gameState = LoadPosition(FENStrings[i]);
            TreeNode root = new TreeNode(gameState.getBoard(), gameState.getEnPassantSquareString(), gameState.getWhitePieces(), gameState.getBlackPieces(), gameState.getA1Castling(), gameState.getH1Castling(), gameState.getA8Castling(), gameState.getH8Castling(), gameState.getMoveCount100(), !gameState.getWhiteMove(), GetHashString(gameState.getBoard(), gameState.getEnPassantSquareString(), gameState.getA1Castling(), gameState.getH1Castling(), gameState.getA8Castling(), gameState.getH8Castling(), gameState.getWhiteMove()), "parenthash", new ArrayList<>(), 0);
            for (int depth = 1; depth <= 3; depth++) {
                long count = CountNodes(root, depth);
                if (count == FENCounts[i][depth - 1]) {System.out.println("Depth " + depth + " for FEN " + i + " successful");}
                else {System.out.println("Depth " + depth + " for FEN " + i + " failed: got " + count + ", expected " + FENCounts[i][depth - 1]);}
            }
        }
    }
    private static TreeNode withMove(TreeNode node, String origin, String destination, char promotion) {
        node.setMove(origin, destination, promotion);
        return node;
    }



    public static String FindKingSquare(Board board, ArrayList<String> pieces, char kingSymbol) {
        for (String piece : pieces) {
            Square s = StringToSquare(piece);
            if (board.getPiece(s.getRow(), s.getCol()) == kingSymbol) return piece;
        }
        return null;
    }

    public static boolean SideToMoveInCheck(TreeNode node) {
        boolean sideToMoveIsWhite = !node.getWhiteMove();
        ArrayList<String> ownPieces = sideToMoveIsWhite ? node.getWhitePieces() : node.getBlackPieces();
        String kingString = FindKingSquare(node.getBoard(), ownPieces, sideToMoveIsWhite ? 'K' : 'k');
        if (kingString == null) return false;
        return CheckIfCheck(node.getBoard(), node.getWhitePieces(), node.getBlackPieces(), StringToSquare(kingString));
    }

    public static double EvaluateForSideToMove(TreeNode node, PlayingModel model) throws InterruptedException {
        boolean sideToMoveIsWhite = !node.getWhiteMove();
        double mine = EvaluateVariablesOfPosition(node.getBoard(), sideToMoveIsWhite, node.getWhitePieces(), node.getBlackPieces(), model, node.getEnPassantSquareString(), node.getA1Castling(), node.getH1Castling(), node.getA8Castling(), node.getH8Castling());
        double theirs = EvaluateVariablesOfPosition(node.getBoard(), !sideToMoveIsWhite, node.getWhitePieces(), node.getBlackPieces(), model, node.getEnPassantSquareString(), node.getA1Castling(), node.getH1Castling(), node.getA8Castling(), node.getH8Castling());
        return (mine - theirs) / 2;
    }

    public static double Negamax(TreeNode node, int depth, int ply, PlayingModel model) throws InterruptedException {
        nodesSearched++;
        if (node.getMoveCount100() >= 100) return 0;
        ArrayList<TreeNode> children = CreateEnemyMovesFromNode(node, node.getHashedPosition());
        if (children.isEmpty()) {
            if (SideToMoveInCheck(node)) return -MATE_SCORE + ply;
            return 0;
        }
        if (depth == 0) return EvaluateForSideToMove(node, model);
        double best = Double.NEGATIVE_INFINITY;
        for (TreeNode child : children) {
            double score = -Negamax(child, depth - 1, ply + 1, model);
            if (score > best) best = score;
        }
        return best;
    }

    public static TreeNode SearchRoot(TreeNode root, int depth, PlayingModel model) throws InterruptedException {
        nodesSearched = 0;
        ArrayList<TreeNode> children = CreateEnemyMovesFromNode(root, root.getHashedPosition());
        TreeNode bestChild = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        for (TreeNode child : children) {
            double score = -Negamax(child, depth - 1, 1, model);
            System.out.println(child.getMoveOrigin() + child.getMoveDestination() + " -> " + score);
            if (score > bestScore) {
                bestScore = score;
                bestChild = child;
            }
        }
        System.out.println("Best: " + bestChild.getMoveOrigin() + bestChild.getMoveDestination()
                + " (" + bestScore + "), nodes: " + nodesSearched);
        return bestChild;
    }

    public static TreeNode MakeRoot(String fen) {
        GameState gameState = LoadPosition(fen);
        return new TreeNode(gameState.getBoard(), gameState.getEnPassantSquareString(), gameState.getWhitePieces(), gameState.getBlackPieces(), gameState.getA1Castling(), gameState.getH1Castling(), gameState.getA8Castling(), gameState.getH8Castling(), gameState.getMoveCount100(), !gameState.getWhiteMove(),   // flag = colour that just moved
                GetHashString(gameState.getBoard(), gameState.getEnPassantSquareString(), gameState.getA1Castling(), gameState.getH1Castling(), gameState.getA8Castling(), gameState.getH8Castling(), gameState.getWhiteMove()), "parentHash", new ArrayList<>(), 0);
    }

    public static double AlphaBeta(TreeNode node, int depth, int ply, double alpha, double beta, PlayingModel model) throws InterruptedException {
        nodesSearched++;
        if (node.getMoveCount100() >= 100) return 0;
        ArrayList<TreeNode> children = CreateEnemyMovesFromNode(node, node.getHashedPosition());
        if (children.isEmpty()) {
            if (SideToMoveInCheck(node)) return -MATE_SCORE + ply;
            return 0;
        }
        if (depth == 0) return EvaluateForSideToMove(node, model);
        double best = Double.NEGATIVE_INFINITY;
        for (TreeNode child : children) {
            double score = -AlphaBeta(child, depth - 1, ply + 1, -beta, -alpha, model);
            if (score > best) best = score;
            if (best > alpha) alpha = best;
            if (alpha >= beta) break;     // the opponent would never allow this line, so stop looking
        }
        return best;
    }

    public static double RootScorePlain(TreeNode root, int depth, PlayingModel model) throws InterruptedException {
        double best = Double.NEGATIVE_INFINITY;
        for (TreeNode child : CreateEnemyMovesFromNode(root, root.getHashedPosition()))
            best = Math.max(best, -Negamax(child, depth - 1, 1, model));
        return best;
    }

    public static double RootScoreAlphaBeta(TreeNode root, int depth, PlayingModel model) throws InterruptedException {
        double alpha = Double.NEGATIVE_INFINITY, beta = Double.POSITIVE_INFINITY, best = alpha;
        for (TreeNode child : CreateEnemyMovesFromNode(root, root.getHashedPosition())) {
            double score = -AlphaBeta(child, depth - 1, 1, -beta, -alpha, model);
            if (score > best) best = score;
            if (best > alpha) alpha = best;
        }
        return best;
    }

    public static void CompareSearches(int depth, PlayingModel model) throws InterruptedException {
        String[] fens = {
                "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
                "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
                "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
                "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"};
        for (int i = 0; i < fens.length; i++) {
            TreeNode root = MakeRoot(fens[i]);
            nodesSearched = 0;
            double plain = RootScorePlain(root, depth, model);
            long plainNodes = nodesSearched;
            nodesSearched = 0;
            double ab = RootScoreAlphaBeta(root, depth, model);
            long abNodes = nodesSearched;
            System.out.println("FEN " + i + ": plain " + plain + " (" + plainNodes + " nodes), alpha-beta "
                    + ab + " (" + abNodes + " nodes) -> " + (plain == ab ? "MATCH" : "MISMATCH"));
        }
    }
}