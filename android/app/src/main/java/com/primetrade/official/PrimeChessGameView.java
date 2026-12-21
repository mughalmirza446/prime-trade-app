package com.primetrade.official;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Offline two-player chess with a rotatable perspective board. */
public final class PrimeChessGameView extends LinearLayout {
    private static final int LIGHT_GOLD = 0xFFE6C47D;
    private static final int CYAN = 0xFF54D9C6;
    private static final String PREFS = "prime_chess_v1";

    static final class Move {
        final int fromRow, fromCol, toRow, toCol;
        final boolean enPassant, castle;
        final char promotion;
        Move(int fr, int fc, int tr, int tc, boolean ep, boolean castle, char promotion) {
            fromRow=fr; fromCol=fc; toRow=tr; toCol=tc;
            enPassant=ep; this.castle=castle; this.promotion=promotion;
        }
        String coordinate() {
            return Engine.squareName(fromRow,fromCol)+"-"+Engine.squareName(toRow,toCol)
                    +(promotion=='Q'?"=Q":promotion=='R'?"=R":promotion=='B'?"=B":promotion=='N'?"=N":"");
        }
    }

    static final class Engine {
        private final char[][] board = new char[8][8];
        private boolean whiteToMove = true;
        private boolean whiteKingSide=true, whiteQueenSide=true;
        private boolean blackKingSide=true, blackQueenSide=true;
        private int epRow=-1, epCol=-1, halfMoveClock=0, fullMoveNumber=1;
        private boolean finished;
        private String result="";
        private final ArrayList<Snapshot> history = new ArrayList<>();
        private final ArrayList<String> moveLog = new ArrayList<>();
        private Move lastMove;

        Engine() { reset(); }

        boolean loadFen(String value) {
            if (value == null) return false;
            String trimmed = value.trim();
            if (trimmed.isEmpty()) return false;
            String[] fields = trimmed.split("\\s+");
            if (fields.length < 4) return false;
            String[] ranks = fields[0].split("/");
            if (ranks.length != 8) return false;

            char[][] parsed = new char[8][8];
            for (int row = 0; row < 8; row++) {
                int col = 0;
                for (int i = 0; i < ranks[row].length(); i++) {
                    char token = ranks[row].charAt(i);
                    if (token >= '1' && token <= '8') {
                        col += token - '0';
                    } else if ("prnbqkPRNBQK".indexOf(token) >= 0) {
                        if (col >= 8) return false;
                        parsed[row][col++] = token;
                    } else {
                        return false;
                    }
                    if (col > 8) return false;
                }
                if (col != 8) return false;
            }

            String rights = fields[2];
            boolean nextWhiteKingSide = rights.indexOf('K') >= 0;
            boolean nextWhiteQueenSide = rights.indexOf('Q') >= 0;
            boolean nextBlackKingSide = rights.indexOf('k') >= 0;
            boolean nextBlackQueenSide = rights.indexOf('q') >= 0;
            int nextEpRow = -1, nextEpCol = -1;
            if (!"-".equals(fields[3])) {
                String ep = fields[3];
                if (ep.length() != 2 || ep.charAt(0) < 'a' || ep.charAt(0) > 'h'
                        || ep.charAt(1) < '1' || ep.charAt(1) > '8') return false;
                nextEpCol = ep.charAt(0) - 'a';
                nextEpRow = 8 - (ep.charAt(1) - '0');
            }
            int nextHalfMove = 0, nextFullMove = 1;
            try { if (fields.length > 4) nextHalfMove = Math.max(0, Integer.parseInt(fields[4])); }
            catch (NumberFormatException ignored) { return false; }
            try { if (fields.length > 5) nextFullMove = Math.max(1, Integer.parseInt(fields[5])); }
            catch (NumberFormatException ignored) { return false; }

            for (int row = 0; row < 8; row++)
                System.arraycopy(parsed[row], 0, board[row], 0, 8);
            whiteToMove = "w".equals(fields[1]);
            if (!whiteToMove && !"b".equals(fields[1])) return false;
            whiteKingSide = nextWhiteKingSide;
            whiteQueenSide = nextWhiteQueenSide;
            blackKingSide = nextBlackKingSide;
            blackQueenSide = nextBlackQueenSide;
            epRow = nextEpRow;
            epCol = nextEpCol;
            halfMoveClock = nextHalfMove;
            fullMoveNumber = nextFullMove;
            finished = false;
            result = "";
            history.clear();
            moveLog.clear();
            lastMove = null;
            return true;
        }

        void reset() {
            char[] back={'r','n','b','q','k','b','n','r'};
            for(int r=0;r<8;r++) for(int c=0;c<8;c++) board[r][c]=0;
            for(int c=0;c<8;c++){
                board[0][c]=back[c];
                board[1][c]='p';
                board[6][c]='P';
                board[7][c]=Character.toUpperCase(back[c]);
            }
            whiteToMove=true;
            whiteKingSide=whiteQueenSide=blackKingSide=blackQueenSide=true;
            epRow=epCol=-1;
            halfMoveClock=0;
            fullMoveNumber=1;
            finished=false;
            result="";
            history.clear();
            moveLog.clear();
            lastMove=null;
        }

        char pieceAt(int row,int col){
            if(!inside(row,col)) return 0;
            return board[row][col];
        }
        boolean isWhiteToMove(){return whiteToMove;}
        boolean isFinished(){return finished;}
        String result(){return result;}
        String turnLabel(){return finished?result:(whiteToMove?"WHITE TO MOVE":"BLACK TO MOVE");}
        boolean canUndo(){return !history.isEmpty();}
        Move lastMove(){return lastMove;}
        List<String> moveLog(){return new ArrayList<>(moveLog);}
        int moveCount(){return moveLog.size();}

        List<Move> legalMovesFrom(int row,int col){
            if(finished||!inside(row,col)) return Collections.emptyList();
            char piece=board[row][col];
            if(piece==0||isWhite(piece)!=whiteToMove) return Collections.emptyList();
            ArrayList<Move> legal=new ArrayList<>();
            for(Move move:pseudoMoves(row,col,piece)){
                if(keepsKingSafe(move,whiteToMove)) legal.add(move);
            }
            return legal;
        }

        List<Move> allLegalMoves(){
            ArrayList<Move> moves=new ArrayList<>();
            if(finished) return moves;
            for(int r=0;r<8;r++) for(int c=0;c<8;c++){
                if(board[r][c]!=0&&isWhite(board[r][c])==whiteToMove)
                    moves.addAll(legalMovesFrom(r,c));
            }
            return moves;
        }

        Engine copyForSearch(){
            Engine copy=new Engine();
            copy.restore(snapshot());
            copy.history.clear();
            copy.moveLog.clear();
            copy.moveLog.addAll(moveLog);
            return copy;
        }

        static int rankForLevel(int level){
            if(level<=5)return 0;
            if(level<=10)return 1;
            if(level<=15)return 2;
            if(level<=20)return 3;
            if(level<=25)return 4;
            if(level<=30)return 5;
            return 6;
        }

        static String rankName(int level){
            switch(rankForLevel(level)){
                case 0:return "STARTER";
                case 1:return "INTERMEDIATE";
                case 2:return "ADVANCED";
                case 3:return "EXPERT";
                case 4:return "ULTRA PRO EXPERT";
                case 5:return "GRANDMASTER";
                default:return "ENGINE ELITE";
            }
        }

        static int searchDepthForLevel(int level){
            if(level<=5)return 1;
            if(level<=10)return 2;
            if(level<=15)return 2;
            if(level<=20)return 3;
            if(level<=25)return 4;
            if(level<=30)return 4;
            return 5;
        }

        static Move chooseComputerMove(Engine livePosition,int level){
            if(livePosition==null||livePosition.finished||livePosition.whiteToMove)return null;
            Engine work=livePosition.copyForSearch();
            SearchState state=new SearchState(level);
            List<Move> roots=orderedMoves(work);
            Move best=null;
            int bestScore=Integer.MIN_VALUE;
            int alpha=Integer.MIN_VALUE+1,beta=Integer.MAX_VALUE-1;
            for(Move move:roots){
                if(Thread.currentThread().isInterrupted())return null;
                work.makeMove(move);
                int score=minimax(work,state.depth-1,alpha,beta,state);
                work.undo();
                if(score>bestScore){bestScore=score;best=move;}
                alpha=Math.max(alpha,bestScore);
                if(state.nodes>=state.nodeLimit)break;
            }
            return best;
        }

        private static int minimax(Engine position,int depth,int alpha,int beta,SearchState state){
            if(position.finished)return evaluateForBlack(position);
            if(Thread.currentThread().isInterrupted())return evaluateForBlack(position);
            List<Move> moves=orderedMoves(position);
            if(moves.isEmpty()){
                boolean check=position.isKingInCheck(position.whiteToMove);
                return check?(position.whiteToMove?30000:-30000):0;
            }
            if(depth<=0||state.nodes>=state.nodeLimit)return evaluateForBlack(position);
            state.nodes++;
            boolean maximizeBlack=!position.whiteToMove;
            int best=maximizeBlack?Integer.MIN_VALUE+1:Integer.MAX_VALUE-1;
            for(Move move:moves){
                if(Thread.currentThread().isInterrupted()||state.nodes>=state.nodeLimit)break;
                position.makeSearchMove(move);
                int score=minimax(position,depth-1,alpha,beta,state);
                position.undo();
                if(maximizeBlack){
                    best=Math.max(best,score);
                    alpha=Math.max(alpha,best);
                }else{
                    best=Math.min(best,score);
                    beta=Math.min(beta,best);
                }
                if(beta<=alpha)break;
            }
            return best==Integer.MIN_VALUE+1||best==Integer.MAX_VALUE-1
                    ?evaluateForBlack(position):best;
        }

        private static List<Move> orderedMoves(Engine position){
            List<Move> moves=position.allLegalMoves();
            moves.sort((a,b)->Integer.compare(moveOrderValue(position,b),moveOrderValue(position,a)));
            return moves;
        }

        private static int moveOrderValue(Engine position,Move move){
            char moving=position.board[move.fromRow][move.fromCol];
            char captured=move.enPassant?position.board[move.fromRow][move.toCol]:position.board[move.toRow][move.toCol];
            int value=pieceValue(captured)*10-pieceValue(moving);
            if(move.promotion!=0)value+=pieceValue(move.promotion);
            if(move.castle)value+=35;
            return value;
        }

        private static int evaluateForBlack(Engine position){
            if(position.finished){
                if(position.result.contains("BLACK WINS"))return 30000;
                if(position.result.contains("WHITE WINS"))return -30000;
                return 0;
            }
            int score=0;
            for(int row=0;row<8;row++)for(int col=0;col<8;col++){
                char piece=position.board[row][col];
                if(piece==0)continue;
                boolean white=Character.isUpperCase(piece);
                char kind=Character.toLowerCase(piece);
                int value=pieceValue(kind);
                int center=6-Math.abs(3-row)-Math.abs(3-col);
                if(kind=='n'||kind=='b')value+=center*5;
                else if(kind=='p')value+=(white?6-row:row-1)*3;
                else if(kind=='q')value+=center*2;
                score+=white?-value:value;
            }
            if(position.isKingInCheck(true))score+=42;
            if(position.isKingInCheck(false))score-=42;
            return score;
        }

        private static int pieceValue(char piece){
            switch(Character.toLowerCase(piece)){
                case 'p':return 100;
                case 'n':return 320;
                case 'b':return 335;
                case 'r':return 500;
                case 'q':return 950;
                case 'k':return 20000;
                default:return 0;
            }
        }

        private static final class SearchState{
            final int depth,nodeLimit;
            int nodes;
            SearchState(int level){
                int n=Math.max(1,Math.min(35,level));
                depth=searchDepthForLevel(n);
                nodeLimit=n<=5?650:n<=10?2000:n<=15?3200:n<=20?5200:n<=25?7600:n<=30?10500:13500;
            }
        }

        boolean move(int fromRow,int fromCol,int toRow,int toCol){
            return move(fromRow,fromCol,toRow,toCol,'Q');
        }

        boolean move(int fromRow,int fromCol,int toRow,int toCol,char requestedPromotion){
            if(finished) return false;
            List<Move> legal=legalMovesFrom(fromRow,fromCol);
            char choice=Character.toUpperCase(requestedPromotion);
            for(Move move:legal){
                if(move.toRow==toRow&&move.toCol==toCol
                        &&(move.promotion==0||move.promotion==choice)){
                    makeMove(move);
                    return true;
                }
            }
            return false;
        }

        boolean undo(){
            if(history.isEmpty()) return false;
            Snapshot state=history.remove(history.size()-1);
            restore(state);
            if(!moveLog.isEmpty()) moveLog.remove(moveLog.size()-1);
            // Snapshot restoration already restores the previous highlight and board state.
            return true;
        }

        boolean isKingInCheck(boolean white){
            int kingRow=-1,kingCol=-1;
            char king=white?'K':'k';
            for(int r=0;r<8;r++) for(int c=0;c<8;c++) if(board[r][c]==king){kingRow=r;kingCol=c;}
            return kingRow>=0&&isSquareAttacked(kingRow,kingCol,!white);
        }

        private ArrayList<Move> pseudoMoves(int row,int col,char piece){
            ArrayList<Move> moves=new ArrayList<>();
            boolean white=isWhite(piece);
            char kind=Character.toLowerCase(piece);
            if(kind=='p'){
                int dir=white?-1:1;
                int start=white?6:1;
                int next=row+dir;
                if(inside(next,col)&&board[next][col]==0){
                    addPawnMove(moves,row,col,next,col,false);
                    int two=row+dir*2;
                    if(row==start&&board[two][col]==0)
                        moves.add(new Move(row,col,two,col,false,false,(char)0));
                }
                for(int dc:new int[]{-1,1}){
                    int nc=col+dc,nr=row+dir;
                    if(!inside(nr,nc)) continue;
                    char target=board[nr][nc];
                    if(target!=0&&isWhite(target)!=white&&Character.toLowerCase(target)!='k')
                        addPawnMove(moves,row,col,nr,nc,false);
                    else if(nr==epRow&&nc==epCol&&target==0)
                        moves.add(new Move(row,col,nr,nc,true,false,(char)0));
                }
            }else if(kind=='n'){
                int[][] steps={{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}};
                for(int[] d:steps)addIfAvailable(moves,row,col,row+d[0],col+d[1],white);
            }else if(kind=='k'){
                for(int dr=-1;dr<=1;dr++)for(int dc=-1;dc<=1;dc++)
                    if(dr!=0||dc!=0)addIfAvailable(moves,row,col,row+dr,col+dc,white);
                addCastles(moves,row,col,white);
            }else{
                int[][] directions;
                if(kind=='b') directions=new int[][]{{-1,-1},{-1,1},{1,-1},{1,1}};
                else if(kind=='r') directions=new int[][]{{-1,0},{1,0},{0,-1},{0,1}};
                else directions=new int[][]{{-1,-1},{-1,1},{1,-1},{1,1},{-1,0},{1,0},{0,-1},{0,1}};
                for(int[] d:directions){
                    int nr=row+d[0],nc=col+d[1];
                    while(inside(nr,nc)){
                        char target=board[nr][nc];
                        if(target==0)moves.add(new Move(row,col,nr,nc,false,false,(char)0));
                        else{
                            if(isWhite(target)!=white&&Character.toLowerCase(target)!='k')
                                moves.add(new Move(row,col,nr,nc,false,false,(char)0));
                            break;
                        }
                        nr+=d[0];nc+=d[1];
                    }
                }
            }
            return moves;
        }

        private void addPawnMove(ArrayList<Move> moves,int fr,int fc,int tr,int tc,boolean ep){
            boolean promotion=tr==0||tr==7;
            if(promotion){
                for(char piece:new char[]{'Q','R','B','N'})
                    moves.add(new Move(fr,fc,tr,tc,ep,false,piece));
            }else{
                moves.add(new Move(fr,fc,tr,tc,ep,false,(char)0));
            }
        }

        private void addIfAvailable(ArrayList<Move> moves,int fr,int fc,int tr,int tc,boolean white){
            if(!inside(tr,tc))return;
            char target=board[tr][tc];
            if(target==0||(isWhite(target)!=white&&Character.toLowerCase(target)!='k'))
                moves.add(new Move(fr,fc,tr,tc,false,false,(char)0));
        }

        private void addCastles(ArrayList<Move> moves,int row,int col,boolean white){
            int home=white?7:0;
            if(row!=home||col!=4||isSquareAttacked(home,4,!white))return;
            boolean kingSide=white?whiteKingSide:blackKingSide;
            boolean queenSide=white?whiteQueenSide:blackQueenSide;
            char rook=white?'R':'r';
            if(kingSide&&board[home][7]==rook&&board[home][5]==0&&board[home][6]==0
                    &&!isSquareAttacked(home,5,!white)&&!isSquareAttacked(home,6,!white))
                moves.add(new Move(home,4,home,6,false,true,(char)0));
            if(queenSide&&board[home][0]==rook&&board[home][1]==0&&board[home][2]==0&&board[home][3]==0
                    &&!isSquareAttacked(home,3,!white)&&!isSquareAttacked(home,2,!white))
                moves.add(new Move(home,4,home,2,false,true,(char)0));
        }

        private boolean keepsKingSafe(Move move,boolean movingWhite){
            char[][] copy=copyBoard();
            applyToBoard(copy,move);
            int kr=-1,kc=-1;char king=movingWhite?'K':'k';
            for(int r=0;r<8;r++)for(int c=0;c<8;c++)if(copy[r][c]==king){kr=r;kc=c;}
            return kr>=0&&!isSquareAttacked(copy,kr,kc,!movingWhite);
        }

        private static void applyToBoard(char[][] target,Move move){
            char piece=target[move.fromRow][move.fromCol];
            target[move.fromRow][move.fromCol]=0;
            if(move.enPassant)target[move.fromRow][move.toCol]=0;
            target[move.toRow][move.toCol]=move.promotion!=0
                    ?(isWhite(piece)?Character.toUpperCase(move.promotion):Character.toLowerCase(move.promotion))
                    :piece;
            if(move.castle){
                if(move.toCol==6){target[move.toRow][5]=target[move.toRow][7];target[move.toRow][7]=0;}
                else{target[move.toRow][3]=target[move.toRow][0];target[move.toRow][0]=0;}
            }
        }

        private boolean isSquareAttacked(int row,int col,boolean byWhite){
            return isSquareAttacked(board,row,col,byWhite);
        }

        private static boolean isSquareAttacked(char[][] b,int row,int col,boolean byWhite){
            int pawnRow=row+(byWhite?1:-1);
            char pawn=byWhite?'P':'p';
            for(int dc:new int[]{-1,1})if(inside(pawnRow,col+dc)&&b[pawnRow][col+dc]==pawn)return true;
            int[][] knights={{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}};
            char knight=byWhite?'N':'n';
            for(int[] d:knights)if(inside(row+d[0],col+d[1])&&b[row+d[0]][col+d[1]]==knight)return true;
            char king=byWhite?'K':'k';
            for(int dr=-1;dr<=1;dr++)for(int dc=-1;dc<=1;dc++)
                if((dr!=0||dc!=0)&&inside(row+dr,col+dc)&&b[row+dr][col+dc]==king)return true;
            int[][] orth={{-1,0},{1,0},{0,-1},{0,1}};
            int[][] diag={{-1,-1},{-1,1},{1,-1},{1,1}};
            if(rayAttacked(b,row,col,byWhite,orth,'r','q'))return true;
            return rayAttacked(b,row,col,byWhite,diag,'b','q');
        }

        private static boolean rayAttacked(char[][] b,int row,int col,boolean byWhite,int[][] rays,char slider,char queen){
            for(int[] d:rays){
                int r=row+d[0],c=col+d[1];
                while(inside(r,c)){
                    char p=b[r][c];
                    if(p!=0){
                        if(isWhite(p)==byWhite){
                            char kind=Character.toLowerCase(p);
                            if(kind==slider||kind==queen)return true;
                        }
                        break;
                    }
                    r+=d[0];c+=d[1];
                }
            }
            return false;
        }

        private void makeMove(Move move){makeMove(move,true);}
        private void makeSearchMove(Move move){makeMove(move,false);}

        private void makeMove(Move move,boolean evaluateResult){
            history.add(snapshot());
            char moving=board[move.fromRow][move.fromCol];
            char captured=move.enPassant?board[move.fromRow][move.toCol]:board[move.toRow][move.toCol];
            applyToBoard(board,move);
            updateCastlingRights(moving,move.fromRow,move.fromCol,captured,move.toRow,move.toCol);
            epRow=epCol=-1;
            if(Character.toLowerCase(moving)=='p'&&Math.abs(move.toRow-move.fromRow)==2){
                epRow=(move.fromRow+move.toRow)/2;epCol=move.fromCol;
            }
            halfMoveClock=(Character.toLowerCase(moving)=='p'||captured!=0)?0:halfMoveClock+1;
            boolean movedWhite=whiteToMove;
            int playedMoveNumber=fullMoveNumber;
            if(!movedWhite)fullMoveNumber++;
            whiteToMove=!whiteToMove;
            lastMove=move;
            moveLog.add(playedMoveNumber+(movedWhite?". ":"... ")+move.coordinate());
            if(evaluateResult)evaluateEndState();
            else if(halfMoveClock>=100){
                finished=true;
                result="50-MOVE RULE · DRAW";
            }else{
                finished=false;
                result="";
            }
        }

        private void updateCastlingRights(char moving,int fr,int fc,char captured,int tr,int tc){
            if(moving=='K'){whiteKingSide=false;whiteQueenSide=false;}
            if(moving=='k'){blackKingSide=false;blackQueenSide=false;}
            if(moving=='R'&&fr==7&&fc==0)whiteQueenSide=false;
            if(moving=='R'&&fr==7&&fc==7)whiteKingSide=false;
            if(moving=='r'&&fr==0&&fc==0)blackQueenSide=false;
            if(moving=='r'&&fr==0&&fc==7)blackKingSide=false;
            if(captured=='R'&&tr==7&&tc==0)whiteQueenSide=false;
            if(captured=='R'&&tr==7&&tc==7)whiteKingSide=false;
            if(captured=='r'&&tr==0&&tc==0)blackQueenSide=false;
            if(captured=='r'&&tr==0&&tc==7)blackKingSide=false;
        }

        private void evaluateEndState(){
            List<Move> legal=allLegalMoves();
            boolean check=isKingInCheck(whiteToMove);
            if(legal.isEmpty()){
                finished=true;
                if(check)result=whiteToMove?"CHECKMATE · BLACK WINS":"CHECKMATE · WHITE WINS";
                else result="STALEMATE · DRAW";
            }else if(halfMoveClock>=100){
                finished=true;result="50-MOVE RULE · DRAW";
            }else if(check)result=whiteToMove?"WHITE KING IN CHECK":"BLACK KING IN CHECK";
            else result="";
        }

        private Snapshot snapshot(){
            return new Snapshot(copyBoard(),whiteToMove,whiteKingSide,whiteQueenSide,
                    blackKingSide,blackQueenSide,epRow,epCol,halfMoveClock,fullMoveNumber,
                    finished,result,lastMove);
        }
        private void restore(Snapshot s){
            for(int r=0;r<8;r++)System.arraycopy(s.board[r],0,board[r],0,8);
            whiteToMove=s.whiteToMove;whiteKingSide=s.wks;whiteQueenSide=s.wqs;
            blackKingSide=s.bks;blackQueenSide=s.bqs;epRow=s.epRow;epCol=s.epCol;
            halfMoveClock=s.halfMoveClock;fullMoveNumber=s.fullMoveNumber;
            finished=s.finished;result=s.result;lastMove=s.lastMove;
        }
        private char[][] copyBoard(){
            char[][] copy=new char[8][8];
            for(int r=0;r<8;r++)System.arraycopy(board[r],0,copy[r],0,8);
            return copy;
        }
        private static boolean inside(int r,int c){return r>=0&&r<8&&c>=0&&c<8;}
        private static boolean isWhite(char p){return Character.isUpperCase(p);}
        private static String squareName(int row,int col){return ""+(char)('a'+col)+(8-row);}

        private static final class Snapshot{
            final char[][] board;final boolean whiteToMove,wks,wqs,bks,bqs;
            final int epRow,epCol,halfMoveClock,fullMoveNumber;
            final boolean finished;final String result;final Move lastMove;
            Snapshot(char[][] b,boolean w,boolean wks,boolean wqs,boolean bks,boolean bqs,
                     int er,int ec,int hm,int fm,boolean f,String result,Move lm){
                board=b;whiteToMove=w;this.wks=wks;this.wqs=wqs;this.bks=bks;this.bqs=bqs;
                epRow=er;epCol=ec;halfMoveClock=hm;fullMoveNumber=fm;finished=f;
                this.result=result;lastMove=lm;
            }
        }
    }

    private final Context context;
    private final Engine engine=new Engine();
    private final BoardView boardView;
    private final TextView statusText,turnText,moveText,whiteCapturedText,blackCapturedText;
    private final SeekBar zoomControl;
    private final PrimeGameViewport.Tracker viewportTracker;
    private boolean computerMode=true;
    private boolean computerThinking=false;
    private boolean suppressLevelSelection=false;
    private int chessLevel=1;
    private int highestUnlockedLevel=1;
    private int selectedRow=-1,selectedCol=-1;
    private char promotionChoice='Q';
    private static final float BOARD_YAW=0f;
    private TextView rankText,modeButton,flipButton;
    private Spinner levelSpinner;
    private ExecutorService aiExecutor;
    private Future<?> aiFuture;
    private long computerGeneration=0L;

    public PrimeChessGameView(Context context){
        super(context);
        this.context=context;
        android.content.SharedPreferences chessPreferences=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        highestUnlockedLevel=Math.max(1,Math.min(35,chessPreferences.getInt("ai_highest_unlocked",1)));
        chessLevel=Math.max(1,Math.min(highestUnlockedLevel,chessPreferences.getInt("ai_selected_level",1)));
        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context,7),PrimeGameUi.dp(context,7),
                PrimeGameUi.dp(context,7),PrimeGameUi.dp(context,12));
        setBackground(PrimeGameUi.gradient(context,0xFF071925,0xFF153E48,0x99D8B879,20));

        LinearLayout hero=PrimeGameUi.panel(context,0xFF1A4B53,0xFF092632,0xCCD9B879,19);
        hero.setOrientation(HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        TextView emblem=PrimeGameUi.text(context,"♔",40,0xFFFFD77C,true);
        emblem.setGravity(Gravity.CENTER);
        hero.addView(emblem,new LayoutParams(PrimeGameUi.dp(context,68),PrimeGameUi.dp(context,68)));
        LinearLayout copy=new LinearLayout(context);
        copy.setOrientation(VERTICAL);
        TextView kicker=PrimeGameUi.text(context,"PRIME ARCADE  /  05 · GRAND ARENA",8,0xFF9BEAF2,true);
        kicker.setLetterSpacing(.12f);
        TextView title=PrimeGameUi.text(context,"3D CHESS PRO",20,Color.WHITE,true);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-condensed",android.graphics.Typeface.BOLD));
        TextView subtitle=PrimeGameUi.text(context,"Computer opponent at far side · 35 numbered difficulty levels",9,0xFFD9E8F4,false);
        copy.addView(kicker);
        LayoutParams titleLp=new LayoutParams(-1,-2);titleLp.topMargin=PrimeGameUi.dp(context,4);copy.addView(title,titleLp);
        LayoutParams subLp=new LayoutParams(-1,-2);subLp.topMargin=PrimeGameUi.dp(context,4);copy.addView(subtitle,subLp);
        hero.addView(copy,new LayoutParams(0,-2,1));
        addView(hero,new LayoutParams(-1,-2));

        LinearLayout levelPanel=PrimeGameUi.panel(context,0xFF17434B,0xFF0A2931,0x99D8B879,15);
        levelPanel.setOrientation(VERTICAL);
        levelPanel.setPadding(PrimeGameUi.dp(context,10),PrimeGameUi.dp(context,8),
                PrimeGameUi.dp(context,10),PrimeGameUi.dp(context,8));
        LinearLayout levelRow=new LinearLayout(context);
        levelRow.setOrientation(HORIZONTAL);
        levelRow.setGravity(Gravity.CENTER_VERTICAL);
        rankText=PrimeGameUi.text(context,"LEVEL 01  ·  STARTER",10,LIGHT_GOLD,true);
        levelRow.addView(rankText,new LayoutParams(0,PrimeGameUi.dp(context,40),1));
        levelSpinner=new Spinner(context);
        levelSpinner.setContentDescription("Select one of the unlocked numbered chess levels");
        levelSpinner.setBackground(PrimeGameUi.solid(context,0xFF102A42,0x9979DCE9,10));
        levelRow.addView(levelSpinner,new LayoutParams(PrimeGameUi.dp(context,154),PrimeGameUi.dp(context,42)));
        levelPanel.addView(levelRow);
        modeButton=PrimeGameUi.button(context,"COMPUTER OPPONENT  ·  ON",
                0xFF2C756F,Color.WHITE,()->toggleComputerMode());
        LayoutParams modeLp=new LayoutParams(-1,PrimeGameUi.dp(context,38));
        modeLp.topMargin=PrimeGameUi.dp(context,5);
        levelPanel.addView(modeButton,modeLp);
        addView(levelPanel,new LayoutParams(-1,-2));
        populateLevelSpinner();

        LinearLayout stats=new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setGravity(Gravity.CENTER);
        turnText=PrimeGameUi.text(context,"WHITE",17,Color.WHITE,true);
        TextView moveCount=PrimeGameUi.text(context,"00",17,LIGHT_GOLD,true);
        addStat(stats,"CURRENT PLAYER",turnText,0xFF55DCCB);
        addStat(stats,"MOVES",moveCount,0xFFFFD477);
        LinearLayout.LayoutParams statsLp=new LayoutParams(-1,PrimeGameUi.dp(context,65));
        statsLp.topMargin=PrimeGameUi.dp(context,8);addView(stats,statsLp);

        statusText=PrimeGameUi.text(context,"WHITE TO MOVE · SELECT A PIECE",10,0xFFE2F3FB,true);
        statusText.setGravity(Gravity.CENTER);
        statusText.setLineSpacing(PrimeGameUi.dp(context,2),1f);
        statusText.setPadding(PrimeGameUi.dp(context,8),PrimeGameUi.dp(context,9),
                PrimeGameUi.dp(context,8),PrimeGameUi.dp(context,9));
        statusText.setBackground(PrimeGameUi.gradient(context,0xFF174B63,0xFF0B2941,0x995BDCEB,12));
        LayoutParams statusLp=new LayoutParams(-1,-2);statusLp.topMargin=PrimeGameUi.dp(context,7);addView(statusText,statusLp);

        boardView=new BoardView(context);
        boardView.setContentDescription("PRIME TRADE 90-degree top-down chessboard with raised 3D pieces. Tap a piece and then a highlighted square to move. Drag a piece onto a legal square or pinch to resize the board.");
        LayoutParams boardLp=new LayoutParams(-1,PrimeGameUi.dp(context,
                PrimeGameViewport.adaptiveSquareDp(
                        context.getResources().getConfiguration().screenWidthDp,
                        context.getResources().getConfiguration().screenHeightDp,
                        220,620,470)));
        boardLp.topMargin=PrimeGameUi.dp(context,5);addView(boardView,boardLp);

        TextView zoomLabel=PrimeGameUi.text(context,"BOARD SIZE  ·  PINCH OR SLIDE",8,0xFFAED6E5,true);
        zoomLabel.setGravity(Gravity.CENTER);
        addView(zoomLabel,new LayoutParams(-1,PrimeGameUi.dp(context,18)));
        zoomControl=new SeekBar(context);
        zoomControl.setMax(100);
        zoomControl.setProgress(50);
        zoomControl.setContentDescription("Zoom the straight 90-degree top-down chessboard in or out");
        zoomControl.setProgressTintList(android.content.res.ColorStateList.valueOf(CYAN));
        zoomControl.setThumbTintList(android.content.res.ColorStateList.valueOf(LIGHT_GOLD));
        zoomControl.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar seekBar,int progress,boolean fromUser){
                if(fromUser){boardView.zoom=.72f+progress/100f*.95f;boardView.geometryWidth=-1;boardView.invalidate();}
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar){}
            @Override public void onStopTrackingTouch(SeekBar seekBar){}
        });
        addView(zoomControl,new LayoutParams(-1,PrimeGameUi.dp(context,30)));

        LinearLayout controls=new LinearLayout(context);
        controls.setOrientation(HORIZONTAL);
        TextView undo=PrimeGameUi.button(context,"↶  UNDO",0xFFEDF4FA,0xFF14344C,()->{
            cancelComputerMove();
            boolean undone=engine.undo();
            if(undone&&computerMode&&!engine.isWhiteToMove()&&engine.canUndo())engine.undo();
            selectedRow=selectedCol=-1;
            updateUi(undone?"LAST TURN RESTORED":"NO MOVE TO UNDO");
            boardView.invalidate();
        });
        flipButton=PrimeGameUi.button(context,"⇄  FLIP BOARD",0xFF2D6480,Color.WHITE,()->{
            boardView.toggleBoardOrientation();
            selectedRow=selectedCol=-1;
            updateUi("BOARD ORIENTATION FLIPPED · FIXED 3D VIEW");
        });
        TextView restart=PrimeGameUi.button(context,"⟲  NEW MATCH",0xFFFFD477,0xFF4A3411,()->confirmRestart());
        addControl(controls,undo);addControl(controls,flipButton);addControl(controls,restart);
        flipButton.setVisibility(computerMode?GONE:VISIBLE);
        LayoutParams controlsLp=new LayoutParams(-1,-2);controlsLp.topMargin=PrimeGameUi.dp(context,8);addView(controls,controlsLp);

        moveText=PrimeGameUi.text(context,"MOVE HISTORY  ·  NO MOVES YET",9,0xFFD1E2ED,false);
        moveText.setPadding(PrimeGameUi.dp(context,10),PrimeGameUi.dp(context,8),
                PrimeGameUi.dp(context,10),PrimeGameUi.dp(context,8));
        moveText.setBackground(PrimeGameUi.solid(context,0xFF10243B,0x5579B8D4,10));
        LayoutParams moveLp=new LayoutParams(-1,-2);moveLp.topMargin=PrimeGameUi.dp(context,7);addView(moveText,moveLp);

        LinearLayout captured=new LinearLayout(context);
        captured.setOrientation(HORIZONTAL);
        whiteCapturedText=PrimeGameUi.text(context,"WHITE CAPTURED  ·  —",8,0xFFE6EEF3,true);
        blackCapturedText=PrimeGameUi.text(context,"BLACK CAPTURED  ·  —",8,LIGHT_GOLD,true);
        captured.addView(whiteCapturedText,new LayoutParams(0,-2,1));
        captured.addView(blackCapturedText,new LayoutParams(0,-2,1));
        LayoutParams capturedLp=new LayoutParams(-1,-2);capturedLp.topMargin=PrimeGameUi.dp(context,6);addView(captured,capturedLp);

        moveCount.setTag("move_count");
        updateUi("WHITE TO MOVE · SELECT A PIECE");
        viewportTracker=new PrimeGameViewport.Tracker(this,this::applyResponsiveLayout);
    }

    private void populateLevelSpinner(){
        if(levelSpinner==null)return;
        ArrayList<String> choices=new ArrayList<>();
        for(int level=1;level<=35;level++){
            String label=String.format(java.util.Locale.US,"LEVEL %02d  ·  %s",level,Engine.rankName(level));
            if(level>highestUnlockedLevel)label+="  ·  LOCKED";
            choices.add(label);
        }
        ArrayAdapter<String> adapter=new ArrayAdapter<>(context,android.R.layout.simple_spinner_item,choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        levelSpinner.setAdapter(adapter);
        levelSpinner.setSelection(Math.max(0,chessLevel-1),false);
        levelSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                if(suppressLevelSelection)return;
                int requested=position+1;
                if(requested>highestUnlockedLevel){
                    Toast.makeText(context,"Win the previous level to unlock this rank.",Toast.LENGTH_SHORT).show();
                    levelSpinner.setSelection(chessLevel-1);
                    return;
                }
                if(requested==chessLevel)return;
                chessLevel=requested;
                context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
                        .edit().putInt("ai_selected_level",chessLevel).apply();
                updateRankDisplay();
                startNewMatch("LEVEL "+String.format(java.util.Locale.US,"%02d",chessLevel)+" · "+Engine.rankName(chessLevel));
            }
            @Override public void onNothingSelected(AdapterView<?> parent){}
        });
        updateRankDisplay();
    }

    private void updateRankDisplay(){
        if(rankText!=null)rankText.setText("LEVEL "+String.format(java.util.Locale.US,"%02d",chessLevel)
                +"  ·  "+Engine.rankName(chessLevel));
        if(modeButton!=null){
            modeButton.setText(computerMode?"COMPUTER OPPONENT  ·  ON":"TWO-PLAYER MODE  ·  ON");
            modeButton.setBackground(PrimeGameUi.solid(context,
                    computerMode?0xFF2C756F:0xFF36536C,0x8879E4E8,12));
        }
        if(flipButton!=null)flipButton.setVisibility(computerMode?GONE:VISIBLE);
    }

    private void toggleComputerMode(){
        cancelComputerMove();
        computerMode=!computerMode;
        if(computerMode)boardView.setBoardOrientation(false);
        updateRankDisplay();
        boardView.invalidate();
        if(computerMode&&!engine.isFinished()&&!engine.isWhiteToMove())startComputerMove();
        else updateUi(computerMode?"COMPUTER OPPONENT READY · WHITE TO MOVE":"TWO-PLAYER MATCH · TAKE TURNS");
    }

    private boolean isHumanTurn(){
        return !computerThinking&&(!computerMode||engine.isWhiteToMove());
    }

    private void cancelComputerMove(){
        computerGeneration++;
        if(aiFuture!=null){aiFuture.cancel(true);aiFuture=null;}
        computerThinking=false;
    }

    private ExecutorService getComputerExecutor(){
        if(aiExecutor==null||aiExecutor.isShutdown()){
            aiExecutor=Executors.newSingleThreadExecutor(r->{
                Thread thread=new Thread(r,"PRIME-TRADE-Chess-AI");
                thread.setDaemon(true);
                return thread;
            });
        }
        return aiExecutor;
    }

    private void startNewMatch(String message){
        cancelComputerMove();
        boardView.cancelMoveAnimation();
        engine.reset();
        selectedRow=selectedCol=-1;
        updateRankDisplay();
        boardView.invalidate();
        updateUi(message==null?"NEW MATCH · WHITE TO MOVE":message);
    }

    private void finishMatch(){
        computerThinking=false;
        String result=engine.result();
        if(computerMode&&result.contains("CHECKMATE")&&result.contains("WHITE WINS")){
            if(chessLevel==highestUnlockedLevel&&highestUnlockedLevel<35){
                highestUnlockedLevel++;
                chessLevel=highestUnlockedLevel;
                context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit()
                        .putInt("ai_highest_unlocked",highestUnlockedLevel)
                        .putInt("ai_selected_level",chessLevel).apply();
                populateLevelSpinner();
                Toast.makeText(context,"LEVEL "+String.format(java.util.Locale.US,"%02d",highestUnlockedLevel)
                        +" UNLOCKED · "+Engine.rankName(highestUnlockedLevel),Toast.LENGTH_LONG).show();
            }else{
                Toast.makeText(context,"YOU DEFEATED THE COMPUTER · "+Engine.rankName(chessLevel),Toast.LENGTH_LONG).show();
            }
            updateUi("YOU WIN · "+result+"  |  NEXT: LEVEL "+String.format(java.util.Locale.US,"%02d",Math.min(35,highestUnlockedLevel)));
        }else{
            updateUi(result);
            if(computerMode&&result.contains("CHECKMATE")&&result.contains("BLACK WINS"))
                Toast.makeText(context,"The computer won. Retry LEVEL "+String.format(java.util.Locale.US,"%02d",chessLevel)+" and try a new strategy.",Toast.LENGTH_LONG).show();
            else if(result.contains("DRAW")||result.contains("STALEMATE"))
                Toast.makeText(context,"Draw match · win to unlock the next level.",Toast.LENGTH_LONG).show();
        }
        boardView.invalidate();
    }

    private void afterHumanMove(){
        selectedRow=selectedCol=-1;
        boardView.invalidate();
        if(engine.isFinished()){
            finishMatch();
            return;
        }
        if(computerMode&&!engine.isWhiteToMove()){
            startComputerMove();
            return;
        }
        updateUi(computerMode?"YOUR TURN · CHOOSE A WHITE PIECE":"MOVE MADE · "+engine.turnLabel());
    }

    private void startComputerMove(){
        if(!computerMode||engine.isFinished()||engine.isWhiteToMove()||computerThinking)return;
        computerThinking=true;
        selectedRow=selectedCol=-1;
        final long generation=++computerGeneration;
        final int currentLevel=chessLevel;
        final Engine position=engine.copyForSearch();
        updateUi("COMPUTER THINKING · "+Engine.rankName(currentLevel));
        boardView.invalidate();
        aiFuture=getComputerExecutor().submit(()->{
            Move reply=Engine.chooseComputerMove(position,currentLevel);
            boardView.post(()->{
                if(generation!=computerGeneration||!computerMode||engine.isFinished()||engine.isWhiteToMove())return;
                computerThinking=false;
                aiFuture=null;
                if(reply==null){
                    updateUi("COMPUTER COULD NOT FIND A LEGAL MOVE · "+engine.result());
                    return;
                }
                engine.makeMove(reply);
                boardView.animateMove(reply.fromRow, reply.fromCol, reply.toRow, reply.toCol,
                        engine.pieceAt(reply.toRow, reply.toCol));
                boardView.invalidate();
                if(engine.isFinished())finishMatch();
                else updateUi("COMPUTER PLAYED "+reply.coordinate()+" · YOUR TURN");
            });
        });
    }

    @Override protected void onDetachedFromWindow(){
        cancelComputerMove();
        if(aiExecutor!=null){aiExecutor.shutdownNow();aiExecutor=null;}
        super.onDetachedFromWindow();
    }

    private void addStat(LinearLayout row,String caption,TextView value,int accent){
        LinearLayout tile=PrimeGameUi.stat(getContext(),caption,value,accent);
        LayoutParams lp=new LayoutParams(0,-1,1);
        if(row.getChildCount()>0)lp.leftMargin=PrimeGameUi.dp(getContext(),7);
        row.addView(tile,lp);
    }
    private void addControl(LinearLayout row,TextView button){
        LayoutParams lp=new LayoutParams(0,PrimeGameUi.dp(getContext(),42),1);
        if(row.getChildCount()>0)lp.leftMargin=PrimeGameUi.dp(getContext(),6);
        row.addView(button,lp);
    }
    private void applyResponsiveLayout(){
        int width=PrimeGameViewport.widthDp(this),height=PrimeGameViewport.heightDp(this);
        LayoutParams boardLp=(LayoutParams)boardView.getLayoutParams();
        int target=PrimeGameViewport.adaptiveSquareDp(width,height,220,430,400);
        if(boardLp.height!=PrimeGameUi.dp(context,target)){
            boardLp.height=PrimeGameUi.dp(context,target);
            boardView.setLayoutParams(boardLp);
        }
        setPadding(PrimeGameUi.dp(context,6),PrimeGameUi.dp(context,5),
                PrimeGameUi.dp(context,6),PrimeGameUi.dp(context,10));
    }

    private void confirmRestart(){
        new android.app.AlertDialog.Builder(context)
                .setTitle("Start a new chess match?")
                .setMessage("The current two-player match and its move history will be reset.")
                .setNegativeButton("KEEP MATCH",null)
                .setPositiveButton("NEW MATCH",(dialog,which)->{
                    Runnable start = () -> {
                        startNewMatch("NEW MATCH · LEVEL "+String.format(java.util.Locale.US,"%02d",chessLevel)+" · WHITE TO MOVE");
                    };
                    if (engine.isFinished() && context instanceof Activity
                            && PrimeTradeAds.showGameInterstitial((Activity) context, start)) return;
                    start.run();
                }).show();
    }

    private String mobileLegalMoveHints() {
        if (selectedRow < 0 || selectedCol < 0 || engine.isFinished() || !isHumanTurn()) return "";
        List<Move> available = engine.legalMovesFrom(selectedRow, selectedCol);
        if (available.isEmpty()) return "NO LEGAL DESTINATIONS";
        StringBuilder result = new StringBuilder("POSSIBLE MOVES · ");
        for (int i = 0; i < available.size(); i++) {
            Move move = available.get(i);
            boolean capture = engine.pieceAt(move.toRow, move.toCol) != 0 || move.enPassant;
            if (i > 0) result.append("   ·   ");
            result.append(capture ? "CAPTURE " : "MOVE ");
            result.append(Engine.squareName(move.toRow, move.toCol).toUpperCase(java.util.Locale.ROOT));
        }
        return result.toString();
    }

    private void onSquareTap(int row,int col){
        if(engine.isFinished()){updateUi(engine.result());return;}
        if(!isHumanTurn()){updateUi("COMPUTER IS THINKING · PLEASE WAIT");return;}
        char piece=engine.pieceAt(row,col);
        if(selectedRow<0){
            if(piece==0||Character.isUpperCase(piece)!=engine.isWhiteToMove()){
                updateUi("SELECT A "+(engine.isWhiteToMove()?"WHITE":"BLACK")+" PIECE");
                return;
            }
            List<Move> legal=engine.legalMovesFrom(row,col);
            if(legal.isEmpty()){updateUi("NO LEGAL MOVE FOR THAT PIECE");return;}
            selectedRow=row;selectedCol=col;
            PrimeGameUi.haptic(this,android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            boardView.invalidate();
            updateUi("PIECE SELECTED · HIGHLIGHTED SQUARES ARE LEGAL");
            return;
        }
        if(row==selectedRow&&col==selectedCol){
            selectedRow=selectedCol=-1;boardView.invalidate();updateUi("SELECTION CLEARED");return;
        }
        if(piece!=0&&Character.isUpperCase(piece)==engine.isWhiteToMove()){
            selectedRow=row;selectedCol=col;boardView.invalidate();updateUi("PIECE SELECTION CHANGED");return;
        }
        char movingPiece=engine.pieceAt(selectedRow,selectedCol);
        if(Character.toLowerCase(movingPiece)=='p'&&(row==0||row==7)){
            int fromRow=selectedRow,fromCol=selectedCol;
            selectedRow=selectedCol=-1;
            showPromotionChooser(fromRow,fromCol,row,col);
            return;
        }
        completeMove(selectedRow,selectedCol,row,col,'Q');
    }

    private void showPromotionChooser(int fromRow,int fromCol,int toRow,int toCol){
        String[] choices={"Queen  ♛","Rook  ♜","Bishop  ♝","Knight  ♞"};
        char[] pieces={'Q','R','B','N'};
        new android.app.AlertDialog.Builder(context)
                .setTitle("Choose pawn promotion")
                .setItems(choices,(dialog,which)->completeMove(fromRow,fromCol,toRow,toCol,pieces[which]))
                .setOnCancelListener(dialog->{
                    selectedRow=fromRow;selectedCol=fromCol;
                    boardView.invalidate();
                    updateUi("PROMOTION PAUSED · CHOOSE A PIECE OR SELECT ANOTHER MOVE");
                })
                .show();
    }

    private void completeMove(int fromRow,int fromCol,int toRow,int toCol,char promotion){
        if(computerThinking)return;
        boolean moved=engine.move(fromRow,fromCol,toRow,toCol,promotion);
        if(moved){
            boardView.animateMove(fromRow, fromCol, toRow, toCol,
                    engine.pieceAt(toRow, toCol));
            PrimeGameUi.haptic(this,android.view.HapticFeedbackConstants.CONFIRM);
            afterHumanMove();
        }else{
            boardView.invalidate();updateUi("ILLEGAL MOVE · CHOOSE A HIGHLIGHTED SQUARE");
        }
    }

    private void updateUi(String message){
        turnText.setText(engine.isFinished()?"DONE":computerThinking?"AI":(engine.isWhiteToMove()?"WHITE":computerMode?"AI":"BLACK"));
        View countView=findViewWithTag("move_count");
        if(countView instanceof TextView)((TextView)countView).setText(String.format(java.util.Locale.US,"%02d",engine.moveCount()));
        String status=engine.isKingInCheck(engine.isWhiteToMove())&&!engine.isFinished()
                ?"CHECK! · "+message:message;
        String legalHints = mobileLegalMoveHints();
        if (!legalHints.isEmpty()) status += "\n" + legalHints + "\nTAP A MARKED SQUARE OR ITS COORDINATE.";
        statusText.setText(status);
        statusText.setContentDescription(status);
        List<String> log=engine.moveLog();
        if(log.isEmpty())moveText.setText("MOVE HISTORY  ·  NO MOVES YET");
        else{
            StringBuilder history=new StringBuilder("MOVE HISTORY");
            int start=Math.max(0,log.size()-8);
            for(int i=start;i<log.size();i++)history.append(i==start?"  ·  ":"     ").append(log.get(i));
            moveText.setText(history.toString());
        }
        whiteCapturedText.setText("WHITE CAPTURED  ·  "+capturedBy(true));
        blackCapturedText.setText("BLACK CAPTURED  ·  "+capturedBy(false));
    }
    private String capturedBy(boolean capturedWhite){
        int[] original={8,2,2,2,1};
        String order="KQRBNP";
        StringBuilder out=new StringBuilder();
        char[] current= new char[6];
        int i=0;
        for(char p:order.toCharArray()){
            int expected=p=='K'?1:p=='Q'?1:p=='R'?2:p=='B'?2:p=='N'?2:8;
            int found=0;
            for(int r=0;r<8;r++)for(int c=0;c<8;c++){
                char on=engine.pieceAt(r,c);
                if(on!=0&&Character.toUpperCase(on)==p
                        &&Character.isUpperCase(on)==capturedWhite)found++;
            }
            int taken=Math.max(0,expected-found);
            for(int k=0;k<taken;k++)out.append(p);
        }
        return out.length()==0?"—":out.toString();
    }

    private final class BoardView extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ScaleGestureDetector scaleDetector;
        private final Path path=new Path();
        private final RectF rect=new RectF();
        private final PointF[][] centers=new PointF[8][8];
        private final float[][] depths=new float[8][8];
        private final ArrayList<Tile> tiles=new ArrayList<>();
        private Bitmap boardSurfaceBitmap;
        private final Paint boardBitmapPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private boolean boardSurfaceCacheUnavailable;
        private int boardSurfaceWidth=-1,boardSurfaceHeight=-1;
        private float boardSurfaceZoom=-1f;
        private boolean boardSurfaceFlipped;
        private float pitch=90f,zoom=1f,phase;
        private int geometryWidth=-1, geometryHeight=-1;
        private float geometryZoom=-1f, geometryPitch=-1f;
        private boolean geometryFlipped;
        private float downX,downY;
        private boolean flipped;
        private int downRow=-1,downCol=-1;
        private boolean moved;
        private ValueAnimator ambient;
        private android.animation.ValueAnimator moveAnimator;
        private int movingFromRow=-1, movingFromCol=-1, movingToRow=-1, movingToCol=-1;
        private char movingPiece;
        private float moveProgress=1f;

        BoardView(Context context){
            super(context);
            setFocusable(true);
            setClickable(true);
            scaleDetector=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                @Override public boolean onScale(ScaleGestureDetector detector){
                    zoom=Math.max(.72f,Math.min(1.67f,zoom*detector.getScaleFactor()));
                    geometryWidth=-1;
                    zoomControl.setProgress(Math.round((zoom-.72f)/.95f*100f));
                    invalidate();
                    return true;
                }
            });
        }
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            if(ambient==null)ambient=PrimeArcadeCanvas.startAmbient(this);
        }
        @Override protected void onDetachedFromWindow(){
            cancelMoveAnimation();
            if(ambient!=null){ambient.cancel();ambient=null;}
            recycleBoardSurface();
            super.onDetachedFromWindow();
        }

        void animateMove(int fromRow,int fromCol,int toRow,int toCol,char piece){
            cancelMoveAnimation();
            if(PrimeGameUi.reducedMotionEnabled(context)||piece==0||getWidth()<=0||getHeight()<=0)return;
            buildTiles();
            movingFromRow=fromRow;movingFromCol=fromCol;
            movingToRow=toRow;movingToCol=toCol;movingPiece=piece;moveProgress=0f;
            final android.animation.ValueAnimator animator=android.animation.ValueAnimator.ofFloat(0f,1f);
            moveAnimator=animator;
            animator.setDuration(PrimeGamePerformanceProfile.moveAnimationDurationMs(context, 390L));
            animator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            final long frameInterval = PrimeGamePerformanceProfile.animationFrameIntervalMs(context);
            final long[] lastFrameAt = {0L};
            animator.addUpdateListener(value->{
                moveProgress=(float)value.getAnimatedValue();
                long now = android.os.SystemClock.uptimeMillis();
                if (now - lastFrameAt[0] >= frameInterval || moveProgress >= 1f) {
                    lastFrameAt[0] = now;
                    invalidate();
                }
            });
            animator.addListener(new android.animation.AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(android.animation.Animator animation){
                    if(moveAnimator==animator){
                        moveAnimator=null;
                        movingFromRow=movingFromCol=movingToRow=movingToCol=-1;
                        movingPiece=0;
                        moveProgress=1f;
                        invalidate();
                    }
                }
            });
            animator.start();
        }

        void cancelMoveAnimation(){
            android.animation.ValueAnimator old=moveAnimator;
            moveAnimator=null;
            if(old!=null)old.cancel();
            movingFromRow=movingFromCol=movingToRow=movingToCol=-1;
            movingPiece=0;
            moveProgress=1f;
        }

        void toggleBoardOrientation(){flipped=!flipped;geometryWidth=-1;invalidate();}
        void setBoardOrientation(boolean value){if(flipped!=value){flipped=value;geometryWidth=-1;invalidate();}}

        private Point3 project(float x,float y,float z){
            double a=Math.toRadians(BOARD_YAW),p=Math.toRadians(pitch);
            float xr=(float)(x*Math.cos(a)-z*Math.sin(a));
            float zr=(float)(x*Math.sin(a)+z*Math.cos(a));
            float yr=(float)(y*Math.cos(p)-zr*Math.sin(p));
            float depth=(float)(zr*Math.cos(p)+y*Math.sin(p));
            float focal=Math.min(getWidth(),getHeight())*1.34f;
            float distance=14.2f/zoom;
            float perspective=focal/Math.max(5f,distance-depth);
            return new Point3(getWidth()*.5f+xr*perspective,
                    getHeight()*.51f-yr*perspective,depth,perspective);
        }

        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
            phase=PrimeArcadeCanvas.phase();
            PrimeArcadeCanvas.backdrop(canvas, paint, w, h,
                    0xFF17465A, 0xFF061C2B, 0xFF37CBB5, 0xFFE0B86F, phase);

            // Ambient arena lights and atmospheric depth.
            PrimeArcadeCanvas.glow(canvas,paint,w*.18f,h*.24f,Math.min(w,h)*.19f,0xFF37CBB5,28);
            PrimeArcadeCanvas.glow(canvas,paint,w*.82f,h*.72f,Math.min(w,h)*.22f,0xFFE0B86F,24);
            buildTiles();
            drawBoardSurface(canvas,w,h);
            drawTileHighlights(canvas);
            drawLegalMarkers(canvas);
            drawPieces(canvas);
            drawHud(canvas);
        }

        private void drawArenaFloor(Canvas canvas){
            Point3 a=project(-4.5f,-.12f,-4.5f),b=project(4.5f,-.12f,-4.5f),
                    c=project(4.5f,-.12f,4.5f),d=project(-4.5f,-.12f,4.5f);
            path.reset();path.moveTo(a.x,a.y);path.lineTo(b.x,b.y);path.lineTo(c.x,c.y);path.lineTo(d.x,d.y);path.close();
            paint.setColor(0xAA050A14);paint.setShadowLayer(PrimeGameUi.dp(context,18),0,PrimeGameUi.dp(context,8),0xAA000000);
            canvas.drawPath(path,paint);paint.clearShadowLayer();
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(PrimeGameUi.dp(context,2.2f));
            paint.setColor(0xAAE2C681);canvas.drawPath(path,paint);paint.setStyle(Paint.Style.FILL);
            PrimeArcadeCanvas.neonFrame(canvas,paint,new RectF(
                    Math.min(Math.min(a.x,b.x),Math.min(c.x,d.x)),
                    Math.min(Math.min(a.y,b.y),Math.min(c.y,d.y)),
                    Math.max(Math.max(a.x,b.x),Math.max(c.x,d.x)),
                    Math.max(Math.max(a.y,b.y),Math.max(c.y,d.y))),
                    PrimeGameUi.dp(context,12),0xFFB47B43,0xFFEAD09A,phase);
        }

        private void buildTiles(){
            int width=getWidth(),height=getHeight();
            if(width<=0||height<=0)return;
            if(geometryWidth==width&&geometryHeight==height
                    &&Float.compare(geometryZoom,zoom)==0
                    &&Float.compare(geometryPitch,pitch)==0
                    &&geometryFlipped==flipped)return;
            geometryWidth=width;geometryHeight=height;
            geometryZoom=zoom;geometryPitch=pitch;geometryFlipped=flipped;
            tiles.clear();
            for(int r=0;r<8;r++)for(int c=0;c<8;c++){
                int viewRow=flipped?7-r:r;
                int viewCol=flipped?7-c:c;
                float x=viewCol-4f,z=viewRow-4f;
                Point3 p1=project(x,0,z),p2=project(x+1,0,z),
                        p3=project(x+1,0,z+1),p4=project(x,0,z+1);
                float dep=(p1.depth+p2.depth+p3.depth+p4.depth)*.25f;
                centers[r][c]=new PointF((p1.x+p2.x+p3.x+p4.x)*.25f,
                        (p1.y+p2.y+p3.y+p4.y)*.25f);
                depths[r][c]=dep;
                tiles.add(new Tile(r,c,p1,p2,p3,p4,dep));
            }
            tiles.sort(Comparator.comparingDouble(t->t.depth));
        }

        private void drawBoardSurface(Canvas canvas,float width,float height){
            int pixelWidth=Math.max(1,Math.round(width));
            int pixelHeight=Math.max(1,Math.round(height));
            boolean sameSurfaceKey=boardSurfaceWidth==pixelWidth
                    &&boardSurfaceHeight==pixelHeight
                    &&Float.compare(boardSurfaceZoom,zoom)==0
                    &&boardSurfaceFlipped==flipped;
            if(!sameSurfaceKey){
                recycleBoardSurface();
                boardSurfaceWidth=pixelWidth;
                boardSurfaceHeight=pixelHeight;
                boardSurfaceZoom=zoom;
                boardSurfaceFlipped=flipped;
                boardSurfaceCacheUnavailable=false;
            }
            if(boardSurfaceBitmap==null&&!boardSurfaceCacheUnavailable){
                try{
                    // Cache the expensive, unchanging wood/ivory materials at native view
                    // resolution. Dynamic selection, pieces and move animations stay live.
                    boardSurfaceBitmap=Bitmap.createBitmap(pixelWidth,pixelHeight,Bitmap.Config.ARGB_8888);
                    Canvas layer=new Canvas(boardSurfaceBitmap);
                    layer.drawColor(Color.TRANSPARENT,android.graphics.PorterDuff.Mode.CLEAR);
                    drawArenaFloor(layer);
                    for(Tile tile:tiles)drawTileBase(layer,tile);
                }catch(OutOfMemoryError|IllegalArgumentException allocationError){
                    recycleBoardSurface();
                    boardSurfaceWidth=pixelWidth;
                    boardSurfaceHeight=pixelHeight;
                    boardSurfaceZoom=zoom;
                    boardSurfaceFlipped=flipped;
                    boardSurfaceCacheUnavailable=true;
                    android.util.Log.w("PRIME TRADE","Chess board cache unavailable; using direct Canvas rendering.",allocationError);
                }
            }
            if(boardSurfaceBitmap!=null){
                canvas.drawBitmap(boardSurfaceBitmap,0f,0f,boardBitmapPaint);
            }else{
                drawArenaFloor(canvas);
                for(Tile tile:tiles)drawTileBase(canvas,tile);
            }
        }

        private void recycleBoardSurface(){
            if(boardSurfaceBitmap!=null&&!boardSurfaceBitmap.isRecycled())boardSurfaceBitmap.recycle();
            boardSurfaceBitmap=null;
            boardSurfaceWidth=boardSurfaceHeight=-1;
            boardSurfaceZoom=-1f;
            boardSurfaceCacheUnavailable=false;
        }

        private void drawTileBase(Canvas canvas,Tile t){
            boolean light=((t.row+t.col)&1)==0;
            path.reset();path.moveTo(t.p1.x,t.p1.y);path.lineTo(t.p2.x,t.p2.y);
            path.lineTo(t.p3.x,t.p3.y);path.lineTo(t.p4.x,t.p4.y);path.close();
            float minX=Math.min(Math.min(t.p1.x,t.p2.x),Math.min(t.p3.x,t.p4.x));
            float maxX=Math.max(Math.max(t.p1.x,t.p2.x),Math.max(t.p3.x,t.p4.x));
            float minY=Math.min(Math.min(t.p1.y,t.p2.y),Math.min(t.p3.y,t.p4.y));
            float maxY=Math.max(Math.max(t.p1.y,t.p2.y),Math.max(t.p3.y,t.p4.y));
            rect.set(minX,minY,maxX,maxY);
            PrimeArcadeCanvas.inlaySurface(canvas,paint,path,rect,!light,
                    PrimeGameUi.dp(context,.65f),phase);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(PrimeGameUi.dp(context,1.05f));
            paint.setColor(light?0xA8FFFFFF:0x99D9B27A);
            canvas.drawPath(path,paint);
            paint.setStrokeWidth(PrimeGameUi.dp(context,.65f));
            paint.setColor(light?0x665C4229:0x9946291A);
            canvas.drawPath(path,paint);
            paint.setStyle(Paint.Style.FILL);
            int viewRow=flipped?7-t.row:t.row;
            int viewCol=flipped?7-t.col:t.col;
            if(viewRow==7){
                Point3 label=project(viewCol-3.5f,0.015f,4.02f);
                paint.setColor(0xB8F3D79D);paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                paint.setTextSize(PrimeGameUi.dp(context,7));paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(String.valueOf((char)('a'+t.col)),label.x,label.y,paint);
            }
            if(viewCol==0){
                Point3 label=project(-4.02f,0.015f,viewRow-3.5f);
                paint.setColor(0xB8F3D79D);paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                paint.setTextSize(PrimeGameUi.dp(context,7));paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(String.valueOf(8-t.row),label.x,label.y,paint);
            }
        }

        private void drawTileHighlights(Canvas canvas){
            Move lastMove=engine.lastMove();
            for(Tile t:tiles){
                boolean last=lastMove!=null&&(
                        (lastMove.fromRow==t.row&&lastMove.fromCol==t.col)
                        ||(lastMove.toRow==t.row&&lastMove.toCol==t.col));
                boolean selected=t.row==selectedRow&&t.col==selectedCol;
                if(!last&&!selected)continue;
                path.reset();path.moveTo(t.p1.x,t.p1.y);path.lineTo(t.p2.x,t.p2.y);
                path.lineTo(t.p3.x,t.p3.y);path.lineTo(t.p4.x,t.p4.y);path.close();
                if(last){
                    paint.setShader(new RadialGradient(centers[t.row][t.col].x,centers[t.row][t.col].y,
                            PrimeGameUi.dp(context,52),new int[]{0xA8F7D98A,0x4479D8C7,0x0079D8C7},
                            null,Shader.TileMode.CLAMP));
                    canvas.drawPath(path,paint);paint.setShader(null);
                }
                if(selected){
                    paint.setShader(new RadialGradient(centers[t.row][t.col].x,centers[t.row][t.col].y,
                            PrimeGameUi.dp(context,48),new int[]{0xA8FFF0B3,0x6679D8C7,0x0079D8C7},
                            null,Shader.TileMode.CLAMP));
                    canvas.drawPath(path,paint);paint.setShader(null);
                    paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(PrimeGameUi.dp(context,1.6f));
                    paint.setColor(0xD9F8D98F);canvas.drawPath(path,paint);paint.setStyle(Paint.Style.FILL);
                }
            }
        }

        private void drawLegalMarkers(Canvas canvas){
            if(selectedRow<0)return;
            float radius=Math.max(PrimeGameUi.dp(context,6f),
                    Math.min(PrimeGameUi.dp(context,11f),Math.min(getWidth(),getHeight())/38f));
            for(Move m:engine.legalMovesFrom(selectedRow,selectedCol)){
                PointF center=centers[m.toRow][m.toCol];
                boolean capture=engine.pieceAt(m.toRow,m.toCol)!=0||m.enPassant;
                if(capture){
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(PrimeGameUi.dp(context,2.5f));
                    paint.setShadowLayer(PrimeGameUi.dp(context,3f),0,0,0xAAFFC05D);
                    paint.setColor(0xFFFFD17C);
                    canvas.drawCircle(center.x,center.y,radius*1.48f,paint);
                    paint.clearShadowLayer();
                }else{
                    paint.setStyle(Paint.Style.FILL);
                    paint.setShadowLayer(PrimeGameUi.dp(context,4f),0,0,0xAA25D9A6);
                    paint.setColor(0xD92EDBA8);
                    canvas.drawCircle(center.x,center.y,radius,paint);
                    paint.clearShadowLayer();
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(PrimeGameUi.dp(context,1.1f));
                    paint.setColor(0xF0E9FFF8);
                    canvas.drawCircle(center.x,center.y,radius*1.12f,paint);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(Math.max(PrimeGameUi.dp(context,6f),radius*.78f));
                paint.setColor(capture?0xFFFFE8B9:0xFFFFFFFF);
                canvas.drawText(Engine.squareName(m.toRow,m.toCol).toUpperCase(java.util.Locale.ROOT),
                        center.x,center.y+PrimeGameUi.dp(context,2.7f),paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.clearShadowLayer();
        }

        private void drawPieces(Canvas canvas){
            boolean animating=moveAnimator!=null&&movingToRow>=0&&movingToCol>=0&&moveProgress<1f;
            // Tiles are already depth-sorted when geometry is rebuilt; reuse that order every frame.
            for(Tile tile:tiles){
                int r=tile.row,c=tile.col;
                if(engine.pieceAt(r,c)==0)continue;
                if(animating&&r==movingToRow&&c==movingToCol)continue;
                drawPiece(canvas,engine.pieceAt(r,c),r,c);
            }
            if(animating){
                PointF from=centers[movingFromRow][movingFromCol];
                PointF to=centers[movingToRow][movingToCol];
                if(from!=null&&to!=null){
                    float x=from.x+(to.x-from.x)*moveProgress;
                    float y=from.y+(to.y-from.y)*moveProgress;
                    Point3 p0=project(movingToCol-3.5f,0,movingToRow-3.5f);
                    Point3 px=project(movingToCol-2.5f,0,movingToRow-3.5f);
                    float cell=(float)Math.hypot(px.x-p0.x,px.y-p0.y);
                    float lift=(float)Math.sin(moveProgress*Math.PI)*cell*.30f;
                    drawPieceAt(canvas,movingPiece,movingToRow,movingToCol,x,y,lift);
                }
            }
        }

        private void drawPiece(Canvas canvas,char piece,int row,int col){
            PointF center=centers[row][col];
            drawPieceAt(canvas,piece,row,col,center.x,center.y,0f);
        }

        private void drawPieceAt(Canvas canvas,char piece,int row,int col,
                float cx,float cy,float lift){
            Point3 p0=project(col-3.5f,0,row-3.5f);
            Point3 px=project(col-2.5f,0,row-3.5f);
            float cell=(float)Math.hypot(px.x-p0.x,px.y-p0.y);
            float h=cell*.82f,w=cell*.70f;
            boolean white=Character.isUpperCase(piece);
            int metal=white?0xFFFFF8E8:0xFFD9E7EE;
            int mid=white?0xFFE4CDA2:0xFF405568;
            int dark=white?0xFF8A6239:0xFF07121F;
            int engraving=white?0xFF795128:0xFFE7C47B;
            float groundY=cy+cell*.08f;
            float baseY=groundY-lift;
            float foot=baseY-cell*.035f;
            float shoulder=baseY-h*.46f;
            // Soft contact shadow and reflected table light ground each piece on its square.
            paint.setShader(new RadialGradient(cx,groundY+cell*.055f,cell*.62f,
                    new int[]{0x99020A12,0x55020A12,0x00020A12},
                    new float[]{0f,.56f,1f},Shader.TileMode.CLAMP));
            rect.set(cx-w*.78f,groundY-cell*.02f,cx+w*.78f,groundY+cell*.23f);
            canvas.drawOval(rect,paint);paint.setShader(null);
            PrimeArcadeCanvas.glow(canvas,paint,cx,baseY-h*.18f,cell*.48f,
                    white?0xFFFFD77A:0xFF56CFE0,selectedRow==row&&selectedCol==col?70:26);
            paint.setShader(new LinearGradient(cx-w*.55f,baseY,cx+w*.55f,baseY+cell*.17f,
                    new int[]{metal,mid,dark},null,Shader.TileMode.CLAMP));
            rect.set(cx-w*.59f,baseY-cell*.10f,cx+w*.59f,baseY+cell*.115f);
            canvas.drawOval(rect,paint);
            paint.setShader(null);
            // Three narrow turned-metal rings give the pedestal a machined, premium profile.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1,cell*.033f));
            paint.setColor(white?0xFFFFE9B5:0xFFE7C77F);
            canvas.drawOval(rect,paint);
            rect.set(cx-w*.48f,baseY-cell*.13f,cx+w*.48f,baseY+cell*.055f);
            paint.setStrokeWidth(Math.max(1,cell*.018f));
            paint.setColor(white?0x99FFFFFF:0x99A9D8E3);
            canvas.drawOval(rect,paint);
            rect.set(cx-w*.40f,baseY-cell*.045f,cx+w*.40f,baseY+cell*.07f);
            paint.setColor(white?0x88794E2A:0xAAE7C77F);
            canvas.drawOval(rect,paint);
            paint.setStyle(Paint.Style.FILL);
            char kind=Character.toLowerCase(piece);
            Path body=new Path();
            paint.setShader(new LinearGradient(cx-w*.42f,shoulder,cx+w*.42f,foot,
                    new int[]{metal,mid,dark},new float[]{0f,.56f,1f},Shader.TileMode.CLAMP));
            if(kind=='r'){
                rect.set(cx-w*.39f,baseY-h*.61f,cx+w*.39f,baseY-h*.08f);
                canvas.drawRoundRect(rect,cell*.07f,cell*.07f,paint);
                rect.set(cx-w*.49f,baseY-h*.68f,cx+w*.49f,baseY-h*.56f);
                canvas.drawRoundRect(rect,cell*.035f,cell*.035f,paint);
                for(int k=-1;k<=1;k++){
                    rect.set(cx+k*w*.28f-cell*.045f,baseY-h*.82f,
                            cx+k*w*.28f+cell*.045f,baseY-h*.64f);
                    canvas.drawRoundRect(rect,cell*.02f,cell*.02f,paint);
                }
                paint.setColor(engraving);
                canvas.drawLine(cx-w*.26f,baseY-h*.43f,cx+w*.26f,baseY-h*.43f,paint);
            }else if(kind=='n'){
                body.moveTo(cx-w*.34f,foot);
                body.cubicTo(cx-w*.20f,baseY-h*.29f,cx-w*.31f,baseY-h*.43f,
                        cx-w*.07f,baseY-h*.55f);
                body.cubicTo(cx+w*.02f,baseY-h*.72f,cx-w*.03f,baseY-h*.79f,
                        cx+w*.10f,baseY-h*.88f);
                body.lineTo(cx+w*.19f,baseY-h*.73f);
                body.cubicTo(cx+w*.40f,baseY-h*.78f,cx+w*.49f,baseY-h*.68f,
                        cx+w*.43f,baseY-h*.57f);
                body.cubicTo(cx+w*.57f,baseY-h*.49f,cx+w*.43f,foot,
                        cx+w*.31f,foot);
                body.close();
                canvas.drawPath(body,paint);
                Path mane=new Path();
                mane.moveTo(cx-w*.05f,baseY-h*.54f);
                mane.lineTo(cx-w*.16f,baseY-h*.63f);
                mane.lineTo(cx-w*.09f,baseY-h*.66f);
                mane.lineTo(cx-w*.21f,baseY-h*.73f);
                mane.lineTo(cx-w*.08f,baseY-h*.73f);
                mane.lineTo(cx+w*.02f,baseY-h*.82f);
                paint.setColor(engraving);
                canvas.drawPath(mane,paint);
                Path ear=new Path();
                ear.moveTo(cx+w*.07f,baseY-h*.82f);
                ear.lineTo(cx+w*.10f,baseY-h*.98f);
                ear.lineTo(cx+w*.22f,baseY-h*.78f);
                ear.close();
                canvas.drawPath(ear,paint);
                paint.setColor(white?0xFF4D3929:0xFFF7E3B5);
                canvas.drawCircle(cx+w*.29f,baseY-h*.67f,cell*.038f,paint);
                paint.setColor(white?0xFFB07D3E:0xFF101820);
                canvas.drawCircle(cx+w*.30f,baseY-h*.67f,cell*.016f,paint);
                paint.setColor(engraving);
                canvas.drawCircle(cx+w*.44f,baseY-h*.57f,cell*.025f,paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1,cell*.018f));
                canvas.drawLine(cx+w*.15f,baseY-h*.52f,cx+w*.30f,baseY-h*.54f,paint);
                paint.setStyle(Paint.Style.FILL);
            }else if(kind=='b'){
                rect.set(cx-w*.31f,baseY-h*.57f,cx+w*.31f,baseY-h*.13f);
                canvas.drawOval(rect,paint);
                body.moveTo(cx-w*.23f,baseY-h*.49f);
                body.cubicTo(cx-w*.32f,baseY-h*.67f,cx-w*.16f,baseY-h*.83f,
                        cx,baseY-h*.91f);
                body.cubicTo(cx+w*.20f,baseY-h*.82f,cx+w*.32f,baseY-h*.68f,
                        cx+w*.23f,baseY-h*.49f);
                body.close();
                canvas.drawPath(body,paint);
                paint.setColor(engraving);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1,cell*.035f));
                canvas.drawLine(cx-w*.10f,baseY-h*.77f,cx+w*.10f,baseY-h*.59f,paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(cx-w*.42f,shoulder,cx+w*.42f,foot,
                        new int[]{metal,mid,dark},new float[]{0f,.56f,1f},Shader.TileMode.CLAMP));
                canvas.drawCircle(cx,baseY-h*.91f,cell*.045f,paint);
            }else if(kind=='p'){
                body.moveTo(cx-w*.31f,foot);
                body.cubicTo(cx-w*.22f,baseY-h*.27f,cx-w*.18f,baseY-h*.37f,
                        cx-w*.10f,baseY-h*.48f);
                body.lineTo(cx+w*.10f,baseY-h*.48f);
                body.cubicTo(cx+w*.18f,baseY-h*.37f,cx+w*.22f,baseY-h*.27f,
                        cx+w*.31f,foot);
                body.close();
                canvas.drawPath(body,paint);
                rect.set(cx-w*.21f,baseY-h*.53f,cx+w*.21f,baseY-h*.46f);
                canvas.drawRoundRect(rect,cell*.04f,cell*.04f,paint);
                rect.set(cx-cell*.17f,baseY-h*.82f,cx+cell*.17f,baseY-h*.52f);
                canvas.drawOval(rect,paint);
                paint.setColor(engraving);
                canvas.drawArc(cx-cell*.14f,baseY-h*.79f,cx+cell*.14f,baseY-h*.55f,
                        190,160,false,paint);
                canvas.drawCircle(cx,baseY-h*.86f,cell*.025f,paint);
            }else{
                body.moveTo(cx-w*.36f,foot);
                body.cubicTo(cx-w*.30f,baseY-h*.28f,cx-w*.17f,baseY-h*.45f,
                        cx-w*.14f,baseY-h*.53f);
                body.lineTo(cx+w*.14f,baseY-h*.53f);
                body.cubicTo(cx+w*.17f,baseY-h*.45f,cx+w*.30f,baseY-h*.28f,
                        cx+w*.36f,foot);
                body.close();
                canvas.drawPath(body,paint);
                rect.set(cx-w*.24f,baseY-h*.57f,cx+w*.24f,baseY-h*.49f);
                canvas.drawRoundRect(rect,cell*.04f,cell*.04f,paint);
                if(kind=='q'){
                    Path crown=new Path();
                    crown.moveTo(cx-w*.27f,baseY-h*.56f);
                    crown.lineTo(cx-w*.22f,baseY-h*.79f);
                    crown.lineTo(cx-w*.08f,baseY-h*.66f);
                    crown.lineTo(cx,baseY-h*.88f);
                    crown.lineTo(cx+w*.09f,baseY-h*.66f);
                    crown.lineTo(cx+w*.23f,baseY-h*.79f);
                    crown.lineTo(cx+w*.28f,baseY-h*.56f);
                    crown.close();
                    canvas.drawPath(crown,paint);
                    paint.setColor(white?0xFFFFE4A0:0xFF62D9E9);
                    for(int k=-2;k<=2;k++){
                        float xx=cx+k*w*.13f;
                        float yy=baseY-h*(k==0?.88f:Math.abs(k)==1?.68f:.79f);
                        canvas.drawCircle(xx,yy,cell*.034f,paint);
                    }
                }else{
                    rect.set(cx-cell*.045f,baseY-h*.91f,cx+cell*.045f,baseY-h*.57f);
                    canvas.drawRoundRect(rect,cell*.02f,cell*.02f,paint);
                    rect.set(cx-w*.18f,baseY-h*.82f,cx+w*.18f,baseY-h*.73f);
                    canvas.drawRoundRect(rect,cell*.025f,cell*.025f,paint);
                    paint.setColor(engraving);
                    canvas.drawCircle(cx,baseY-h*.92f,cell*.028f,paint);
                }
            }
            // A narrow travelling reflection makes the ivory and graphite pieces look lacquered.
            rect.set(cx-w*.27f,baseY-h*.78f,cx+w*.02f,baseY-h*.20f);
            paint.setShader(new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,
                    new int[]{white?0xBFFFFFFF:0xAAE8F7FF,
                            white?0x33FFFFFF:0x3397D7EA,0x00FFFFFF},
                    new float[]{0f,.42f,1f},Shader.TileMode.CLAMP));
            canvas.drawOval(rect,paint);
            paint.setShader(null);
            paint.setColor(white?0x66FFFFFF:0x88F4E1B0);
            canvas.drawOval(cx-w*.32f,baseY-cell*.07f,cx-w*.02f,baseY-cell*.018f,paint);        }

        private void drawHud(Canvas canvas){
            paint.setColor(0xAA081726);
            rect.set(PrimeGameUi.dp(context,7),PrimeGameUi.dp(context,6),
                    getWidth()-PrimeGameUi.dp(context,7),PrimeGameUi.dp(context,30));
            canvas.drawRoundRect(rect,PrimeGameUi.dp(context,10),PrimeGameUi.dp(context,10),paint);
            paint.setColor(0xFFE6D39F);paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextSize(PrimeGameUi.dp(context,8));
            canvas.drawText("90° TOP-DOWN TABLE  ·  RAISED 3D PIECES  ·  TAP OR DRAG",
                    getWidth()*.5f,PrimeGameUi.dp(context,21),paint);
        }

        private int[] hitSquare(float x,float y){
            float best=Float.MAX_VALUE;int[] result=null;
            for(int r=0;r<8;r++)for(int c=0;c<8;c++){
                PointF p=centers[r][c];if(p==null)continue;
                float dx=p.x-x,dy=p.y-y,dist=dx*dx+dy*dy;
                if(dist<best){best=dist;result=new int[]{r,c};}
            }
            float threshold=Math.min(getWidth(),getHeight())*.105f;
            return best<=threshold*threshold?result:null;
        }

        @Override public boolean onTouchEvent(MotionEvent event){
            scaleDetector.onTouchEvent(event);
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_POINTER_DOWN){moved=true;return true;}
            if(event.getPointerCount()>1)return true;
            if(action==MotionEvent.ACTION_DOWN){
                downX=event.getX();downY=event.getY();moved=false;
                int[] sq=hitSquare(downX,downY);
                downRow=sq==null?-1:sq[0];downCol=sq==null?-1:sq[1];
                ViewParent parent=getParent();if(parent!=null)parent.requestDisallowInterceptTouchEvent(true);
                return true;
            }
            if(action==MotionEvent.ACTION_MOVE){
                float dx=event.getX()-downX,dy=event.getY()-downY;
                float slop=android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if(Math.abs(dx)>slop||Math.abs(dy)>slop)moved=true;
                return true;
            }
            if(action==MotionEvent.ACTION_UP){
                ViewParent parent=getParent();if(parent!=null)parent.requestDisallowInterceptTouchEvent(false);
                float distance=(float)Math.hypot(event.getX()-downX,event.getY()-downY);
                if(moved&&downRow>=0&&distance>android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop()*2){
                    int[] end=hitSquare(event.getX(),event.getY());
                    if(end!=null&&isHumanTurn()&&engine.pieceAt(downRow,downCol)!=0
                            &&Character.isUpperCase(engine.pieceAt(downRow,downCol))==engine.isWhiteToMove()
                            &&engine.move(downRow,downCol,end[0],end[1])){
                        afterHumanMove();invalidate();return true;
                    }
                }else if(!moved){
                    int[] sq=hitSquare(event.getX(),event.getY());
                    if(sq!=null)onSquareTap(sq[0],sq[1]);
                }
                invalidate();performClick();return true;
            }
            if(action==MotionEvent.ACTION_CANCEL){
                ViewParent parent=getParent();if(parent!=null)parent.requestDisallowInterceptTouchEvent(false);
                return true;
            }
            return true;
        }
    }

    private static final class Point3{
        final float x,y,depth,perspective;
        Point3(float x,float y,float d,float p){this.x=x;this.y=y;depth=d;perspective=p;}
    }
    private static final class Tile{
        final int row,col;final Point3 p1,p2,p3,p4;final float depth;
        Tile(int r,int c,Point3 a,Point3 b,Point3 d,Point3 e,float z){
            row=r;col=c;p1=a;p2=b;p3=d;p4=e;depth=z;
        }
    }
}
