package ui;

import chess.ChessGame;
import chess.ChessPiece;
import chess.ChessPosition;

public final class InputParser {

    private InputParser() {
    }

    public static ChessPosition parseSquare(String text) {
        if (text.length() != 2) {
            return null;
        }
        char file = Character.toLowerCase(text.charAt(0));
        char rank = text.charAt(1);
        if (file < 'a' || file > 'h' || rank < '1' || rank > '8') {
            return null;
        }
        return new ChessPosition(rank - '0', file - 'a' + 1);
    }

    public static ChessPiece.PieceType parsePromotion(String text) {
        return switch (text.toLowerCase()) {
            case "queen", "q" -> ChessPiece.PieceType.QUEEN;
            case "rook", "r" -> ChessPiece.PieceType.ROOK;
            case "bishop", "b" -> ChessPiece.PieceType.BISHOP;
            case "knight", "n" -> ChessPiece.PieceType.KNIGHT;
            default -> null;
        };
    }

    public static ChessGame.TeamColor parseColor(String text) {
        return switch (text.toLowerCase()) {
            case "white" -> ChessGame.TeamColor.WHITE;
            case "black" -> ChessGame.TeamColor.BLACK;
            default -> null;
        };
    }
}
