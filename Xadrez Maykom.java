/*
 * ChessGUI_SingleFile.java
 * Jogo de Xadrez completo em um único arquivo Java
 */

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.io.*;
import java.net.URL;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.List;
import java.util.function.Supplier;
import java.awt.Color;
import java.util.concurrent.ExecutionException;

public class Main {

    // ---------------------- Tipos ----------------------
    enum PlayerColor { WHITE, BLACK }
    enum PieceType { PAWN, ROOK, KNIGHT, BISHOP, QUEEN, KING }
    enum GameState { PLAYING, CHECK, CHECKMATE, STALEMATE, DRAW }

    static class Piece {
        PieceType type;
        PlayerColor color;
        boolean hasMoved;
        int moveCount;
        Piece(PieceType t, PlayerColor c){ this.type=t; this.color=c; this.hasMoved=false; this.moveCount=0; }
        public String toString(){ return (color==PlayerColor.WHITE?"W":"B")+""+type; }

        @Override
        public Piece clone() {
            Piece p = new Piece(this.type, this.color);
            p.hasMoved = this.hasMoved;
            p.moveCount = this.moveCount;
            return p;
        }
    }

    static class Move {
        int r1,c1,r2,c2;
        Piece captured;
        boolean isEnPassant=false, isCastling=false, isPromotion=false;
        PieceType promotionType=null;
        int halfmoveClock;
        int[] enPassantTarget;
        Move(int a,int b,int c,int d){r1=a;c1=b;r2=c;c2=d;}
        public String toString(){return coordToAlg(r1,c1)+"->"+coordToAlg(r2,c2);}

        public String toAlgebraicNotation() {
            StringBuilder notation = new StringBuilder();

            // Peça que está se movendo (exceto para peões)
            if (captured != null && captured.type != PieceType.PAWN) {
                notation.append(getPieceSymbol(captured.type));
            }

            // Casa de origem (apenas se necessário para desambiguação)
            notation.append(coordToAlg(r1, c1));

            // Captura
            if (captured != null) {
                notation.append("x");
            } else {
                notation.append("-");
            }

            // Casa de destino
            notation.append(coordToAlg(r2, c2));

            // Promoção
            if (isPromotion && promotionType != null) {
                notation.append("=").append(getPieceSymbol(promotionType));
            }

            return notation.toString();
        }

        private String getPieceSymbol(PieceType type) {
            switch(type) {
                case KING: return "K";
                case QUEEN: return "Q";
                case ROOK: return "R";
                case BISHOP: return "B";
                case KNIGHT: return "N";
                default: return "";
            }
        }
    }

    // ---------------------- Estado ----------------------
    Piece[][] board = new Piece[8][8];
    PlayerColor turn = PlayerColor.WHITE;
    List<Move> history = new ArrayList<>();
    int[] enPassantTarget = null;
    int halfmoveClock=0, fullmoveNumber=1;
    GameState gameState = GameState.PLAYING;
    boolean gameOver = false;

    // GUI
    JFrame frame;
    BoardPanel boardPanel;
    JLabel statusLabel;
    JTextArea moveHistoryArea;
    Map<String, Image> images = new HashMap<>();
    boolean imagesLoaded = false;
    boolean useUnicode = true; // Fallback para Unicode se imagens não carregarem

    // Modo de jogo
    int gameMode = 0; // 0 = PvP, 1 = PvAI
    int aiDifficulty = 2; // 1 = Fácil, 2 = Médio, 3 = Difícil
    PlayerColor aiColor = PlayerColor.BLACK;

    // Cores
    final Color WHITE_PIECE_COLOR = new Color(255, 255, 255);
    final Color BLACK_PIECE_COLOR = new Color(0, 0, 0);
    final Color WHITE_SQUARE_COLOR = new Color(51, 51, 51);
    final Color BLACK_SQUARE_COLOR = new Color(255, 0, 0);
    final Color HIGHLIGHT_COLOR = new Color(255, 255, 0, 128);
    final Color POSSIBLE_MOVE_COLOR = new Color(0, 255, 0, 80);
    final Color LAST_MOVE_COLOR = new Color(173, 216, 230, 100);
    final Color CHECK_COLOR = new Color(255, 0, 0, 100);

    // Emojis Unicode CORRIGIDOS
    final Map<String, String> unicodePieces = new HashMap<String, String>() {{
        put("white_king", "♔");
        put("white_queen", "♕");
        put("white_rook", "♖");
        put("white_bishop", "♗");
        put("white_knight", "♘");
        put("white_pawn", "♙");
        put("black_king", "♚");
        put("black_queen", "♛");
        put("black_rook", "♜");
        put("black_bishop", "♝");
        put("black_knight", "♞");
        put("black_pawn", "♟");
    }};

    // Valores das peças para avaliação da IA
    final Map<PieceType, Integer> pieceValues = new HashMap<PieceType, Integer>() {{
        put(PieceType.PAWN, 100);
        put(PieceType.KNIGHT, 320);
        put(PieceType.BISHOP, 330);
        put(PieceType.ROOK, 500);
        put(PieceType.QUEEN, 900);
        put(PieceType.KING, 10000);
    }};

    // Tabelas de posição para avaliação da IA
    final int[][] pawnPositionValues = {
            {0,  0,  0,  0,  0,  0,  0,  0},
            {50, 50, 50, 50, 50, 50, 50, 50},
            {10, 10, 20, 30, 30, 20, 10, 10},
            {5,  5, 10, 25, 25, 10,  5,  5},
            {0,  0,  0, 20, 20,  0,  0,  0},
            {5, -5,-10,  0,  0,-10, -5,  5},
            {5, 10, 10,-20,-20, 10, 10,  5},
            {0,  0,  0,  0,  0,  0,  0,  0}
    };

    final int[][] knightPositionValues = {
            {-50,-40,-30,-30,-30,-30,-40,-50},
            {-40,-20,  0,  0,  0,  0,-20,-40},
            {-30,  0, 10, 15, 15, 10,  0,-30},
            {-30,  5, 15, 20, 20, 15,  5,-30},
            {-30,  0, 15, 20, 20, 15,  0,-30},
            {-30,  5, 10, 15, 15, 10,  5,-30},
            {-40,-20,  0,  5,  5,  0,-20,-40},
            {-50,-40,-30,-30,-30,-30,-40,-50}
    };

    final int[][] bishopPositionValues = {
            {-20,-10,-10,-10,-10,-10,-10,-20},
            {-10,  0,  0,  0,  0,  0,  0,-10},
            {-10,  0, 10, 10, 10, 10,  0,-10},
            {-10,  5,  5, 10, 10,  5,  5,-10},
            {-10,  0, 10, 10, 10, 10,  0,-10},
            {-10, 10, 10, 10, 10, 10, 10,-10},
            {-10,  5,  0,  0,  0,  0,  5,-10},
            {-20,-10,-10,-10,-10,-10,-10,-20}
    };

    final int[][] rookPositionValues = {
            {0,  0,  0,  0,  0,  0,  0,  0},
            {5, 10, 10, 10, 10, 10, 10,  5},
            {-5,  0,  0,  0,  0,  0,  0, -5},
            {-5,  0,  0,  0,  0,  0,  0, -5},
            {-5,  0,  0,  0,  0,  0,  0, -5},
            {-5,  0,  0,  0,  0,  0,  0, -5},
            {-5,  0,  0,  0,  0,  0,  0, -5},
            {0,  0,  0,  5,  5,  0,  0,  0}
    };

    final int[][] queenPositionValues = {
            {-20,-10,-10, -5, -5,-10,-10,-20},
            {-10,  0,  0,  0,  0,  0,  0,-10},
            {-10,  0,  5,  5,  5,  5,  0,-10},
            {-5,  0,  5,  5,  5,  5,  0, -5},
            {0,  0,  5,  5,  5,  5,  0, -5},
            {-10,  5,  5,  5,  5,  5,  0,-10},
            {-10,  0,  5,  0,  0,  0,  0,-10},
            {-20,-10,-10, -5, -5,-10,-10,-20}
    };

    final int[][] kingPositionValues = {
            {-30,-40,-40,-50,-50,-40,-40,-30},
            {-30,-40,-40,-50,-50,-40,-40,-30},
            {-30,-40,-40,-50,-50,-40,-40,-30},
            {-30,-40,-40,-50,-50,-40,-40,-30},
            {-20,-30,-30,-40,-40,-30,-30,-20},
            {-10,-20,-20,-20,-20,-20,-20,-10},
            {20, 20,  0,  0,  0,  0, 20, 20},
            {20, 30, 10,  0,  0, 10, 30, 20}
    };

    // AI
    Random rng = new Random();

    // ---------------------- URLs das imagens ----------------------
    final Map<String,String> imageURLs = new LinkedHashMap<String,String>(){{
        put("white_pawn", "https://upload.wikimedia.org/wikipedia/commons/4/45/Chess_plt45.svg");
        put("white_rook", "https://upload.wikimedia.org/wikipedia/commons/7/72/Chess_rlt45.svg");
        put("white_knight", "https://upload.wikimedia.org/wikipedia/commons/7/70/Chess_nlt45.svg");
        put("white_bishop", "https://upload.wikimedia.org/wikipedia/commons/b/b1/Chess_blt45.svg");
        put("white_queen", "https://upload.wikimedia.org/wikipedia/commons/1/15/Chess_qlt45.svg");
        put("white_king", "https://upload.wikimedia.org/wikipedia/commons/4/42/Chess_klt45.svg");
        put("black_pawn", "https://upload.wikimedia.org/wikipedia/commons/c/c7/Chess_pdt45.svg");
        put("black_rook", "https://upload.wikimedia.org/wikipedia/commons/f/ff/Chess_rdt45.svg");
        put("black_knight", "https://upload.wikimedia.org/wikipedia/commons/e/ef/Chess_ndt45.svg");
        put("black_bishop", "https://upload.wikimedia.org/wikipedia/commons/9/98/Chess_bdt45.svg");
        put("black_queen", "https://upload.wikimedia.org/wikipedia/commons/4/47/Chess_qdt45.svg");
        put("black_king", "https://upload.wikimedia.org/wikipedia/commons/f/f0/Chess_kdt45.svg");
    }};

    // ---------------------- Inicialização ----------------------
    public Main(){
        showMainMenu();
    }

    void showMainMenu() {
        JFrame menuFrame = new JFrame("Xadrez - Menu Principal");
        menuFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        menuFrame.setSize(500, 400);
        menuFrame.setLayout(new BorderLayout());
        menuFrame.setLocationRelativeTo(null);

        JPanel titlePanel = new JPanel();
        titlePanel.setBackground(new Color(50, 50, 50));
        JLabel titleLabel = new JLabel("XADREZ", JLabel.CENTER);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 42));
        titleLabel.setForeground(Color.WHITE);
        titlePanel.add(titleLabel);

        JPanel menuPanel = new JPanel();
        menuPanel.setLayout(new GridLayout(4, 1, 10, 10));
        menuPanel.setBorder(BorderFactory.createEmptyBorder(20, 50, 20, 50));
        menuPanel.setBackground(new Color(240, 240, 240));

        JButton pvpButton = new JButton("Jogador vs Jogador");
        JButton pveWhiteButton = new JButton("Jogador (Branco) vs IA (Preto)");
        JButton pveBlackButton = new JButton("Jogador (Preto) vs IA (Branco)");
        JButton loadButton = new JButton("Carregar Jogo");

        styleButton(pvpButton);
        styleButton(pveWhiteButton);
        styleButton(pveBlackButton);
        styleButton(loadButton);

        pvpButton.addActionListener(e -> {
            gameMode = 0;
            aiColor = PlayerColor.BLACK;
            menuFrame.dispose();
            initBoardState();
            createAndShowGUI();
        });

        pveWhiteButton.addActionListener(e -> {
            gameMode = 1;
            aiColor = PlayerColor.BLACK;
            menuFrame.dispose();
            showDifficultyDialog();
        });

        pveBlackButton.addActionListener(e -> {
            gameMode = 1;
            aiColor = PlayerColor.WHITE;
            menuFrame.dispose();
            showDifficultyDialog();
        });

        loadButton.addActionListener(e -> {
            menuFrame.dispose();
            loadGame();
        });

        menuPanel.add(pvpButton);
        menuPanel.add(pveWhiteButton);
        menuPanel.add(pveBlackButton);
        menuPanel.add(loadButton);

        menuFrame.add(titlePanel, BorderLayout.NORTH);
        menuFrame.add(menuPanel, BorderLayout.CENTER);
        menuFrame.setVisible(true);
    }

    void showDifficultyDialog() {
        JDialog difficultyDialog = new JDialog(frame, "Dificuldade da IA", true);
        difficultyDialog.setSize(350, 250);
        difficultyDialog.setLayout(new BorderLayout());
        difficultyDialog.setLocationRelativeTo(null);

        JPanel panel = new JPanel();
        panel.setLayout(new GridLayout(5, 1, 10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        JLabel label = new JLabel("Escolha a dificuldade da IA:", JLabel.CENTER);
        panel.add(label);

        JRadioButton easyButton = new JRadioButton("Fácil (Aleatório)");
        JRadioButton mediumButton = new JRadioButton("Médio (Minimax - 2)");
        JRadioButton hardButton = new JRadioButton("Difícil (AlfaBeta - 4)");

        mediumButton.setSelected(true);

        ButtonGroup group = new ButtonGroup();
        group.add(easyButton);
        group.add(mediumButton);
        group.add(hardButton);

        panel.add(easyButton);
        panel.add(mediumButton);
        panel.add(hardButton);

        JButton startButton = new JButton("Iniciar Jogo");
        startButton.addActionListener(e -> {
            if (easyButton.isSelected()) aiDifficulty = 1;
            else if (mediumButton.isSelected()) aiDifficulty = 2;
            else if (hardButton.isSelected()) aiDifficulty = 3;

            difficultyDialog.dispose();
            initBoardState();
            createAndShowGUI();
        });

        difficultyDialog.add(panel, BorderLayout.CENTER);
        difficultyDialog.add(startButton, BorderLayout.SOUTH);
        difficultyDialog.setVisible(true);
    }

    void styleButton(JButton button) {
        button.setBackground(new Color(70, 130, 180));
        button.setForeground(Color.WHITE);
        button.setFont(new Font("Arial", Font.BOLD, 14));
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent evt) {
                button.setBackground(new Color(100, 149, 237));
            }
            public void mouseExited(MouseEvent evt) {
                button.setBackground(new Color(70, 130, 180));
            }
        });
    }

    void initBoardState(){
        for(int r=0;r<8;r++) for(int c=0;c<8;c++) board[r][c]=null;

        // Peças brancas
        board[7][0]=new Piece(PieceType.ROOK, PlayerColor.WHITE);
        board[7][1]=new Piece(PieceType.KNIGHT, PlayerColor.WHITE);
        board[7][2]=new Piece(PieceType.BISHOP, PlayerColor.WHITE);
        board[7][3]=new Piece(PieceType.QUEEN, PlayerColor.WHITE);
        board[7][4]=new Piece(PieceType.KING, PlayerColor.WHITE);
        board[7][5]=new Piece(PieceType.BISHOP, PlayerColor.WHITE);
        board[7][6]=new Piece(PieceType.KNIGHT, PlayerColor.WHITE);
        board[7][7]=new Piece(PieceType.ROOK, PlayerColor.WHITE);
        for(int c=0;c<8;c++) board[6][c]=new Piece(PieceType.PAWN, PlayerColor.WHITE);

        // Peças pretas
        board[0][0]=new Piece(PieceType.ROOK, PlayerColor.BLACK);
        board[0][1]=new Piece(PieceType.KNIGHT, PlayerColor.BLACK);
        board[0][2]=new Piece(PieceType.BISHOP, PlayerColor.BLACK);
        board[0][3]=new Piece(PieceType.QUEEN, PlayerColor.BLACK);
        board[0][4]=new Piece(PieceType.KING, PlayerColor.BLACK);
        board[0][5]=new Piece(PieceType.BISHOP, PlayerColor.BLACK);
        board[0][6]=new Piece(PieceType.KNIGHT, PlayerColor.BLACK);
        board[0][7]=new Piece(PieceType.ROOK, PlayerColor.BLACK);
        for(int c=0;c<8;c++) board[1][c]=new Piece(PieceType.PAWN, PlayerColor.BLACK);

        turn = PlayerColor.WHITE;
        history.clear();
        enPassantTarget=null;
        halfmoveClock=0;
        fullmoveNumber=1;
        gameState = GameState.PLAYING;
        gameOver = false;
    }

    void loadImagesAsync(){
        imagesLoaded = false;
        useUnicode = false;

        SwingWorker<Void,Void> worker = new SwingWorker<Void,Void>(){
            protected Void doInBackground() throws Exception{
                Map<String,Image> tmp = new HashMap<>();
                for(Map.Entry<String,String> e : imageURLs.entrySet()){
                    try{
                        URL url = new URL(e.getValue());
                        BufferedImage img = ImageIO.read(url);
                        if(img!=null) {
                            Image scaledImg = img.getScaledInstance(60, 60, Image.SCALE_SMOOTH);
                            tmp.put(e.getKey(), scaledImg);
                        }
                    }catch(Exception ex){
                        System.err.println("Erro ao carregar imagem: " + e.getKey() + " - " + ex.getMessage());
                    }
                }
                images = tmp;
                imagesLoaded = !images.isEmpty();
                if (!imagesLoaded) {
                    useUnicode = true;
                }
                return null;
            }
            protected void done(){
                boardPanel.repaint();
            }
        };
        worker.execute();
    }

    void createAndShowGUI(){
        frame = new JFrame("Xadrez - Java");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLayout(new BorderLayout());

        boardPanel = new BoardPanel();
        frame.add(boardPanel, BorderLayout.CENTER);

        // Painel lateral com histórico de movimentos
        JPanel sidePanel = new JPanel(new BorderLayout());
        sidePanel.setPreferredSize(new Dimension(200, 0));

        JLabel historyLabel = new JLabel("Histórico de Movimentos:");
        historyLabel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
        sidePanel.add(historyLabel, BorderLayout.NORTH);

        moveHistoryArea = new JTextArea();
        moveHistoryArea.setEditable(false);
        moveHistoryArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        JScrollPane scrollPane = new JScrollPane(moveHistoryArea);
        sidePanel.add(scrollPane, BorderLayout.CENTER);

        frame.add(sidePanel, BorderLayout.EAST);

        JPanel bottom = new JPanel(new BorderLayout());
        statusLabel = new JLabel("Turno: Branco");
        bottom.add(statusLabel, BorderLayout.CENTER);

        JPanel controls = new JPanel();
        JButton newBtn = new JButton("Novo Jogo");
        JButton menuBtn = new JButton("Menu Principal");
        JButton undoBtn = new JButton("Desfazer");
        JButton saveBtn = new JButton("Salvar");

        controls.add(newBtn);
        controls.add(menuBtn);
        controls.add(undoBtn);
        controls.add(saveBtn);

        bottom.add(controls, BorderLayout.EAST);
        frame.add(bottom, BorderLayout.SOUTH);

        newBtn.addActionListener(e->{
            initBoardState();
            boardPanel.clearSelection();
            boardPanel.repaint();
            updateStatus();
            updateMoveHistory();
        });
        menuBtn.addActionListener(e->{ frame.dispose(); showMainMenu(); });
        undoBtn.addActionListener(e->{
            if(history.size()>0){
                undoMove();
                boardPanel.clearSelection();
                boardPanel.repaint();
                updateStatus();
                updateMoveHistory();
            }
        });
        saveBtn.addActionListener(e->{ saveGame(); });

        frame.setSize(800, 600);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);

        loadImagesAsync();
        repaintLater();

        // Se for modo IA e a IA começa, fazer movimento
        if (gameMode == 1 && turn == aiColor) {
            makeAIMove();
        }
    }

    // Método makeAIMove() adicionado para corrigir o erro
    void makeAIMove() {
        new Thread(() -> {
            try { Thread.sleep(500); } catch (Exception ex) {}
            SwingUtilities.invokeLater(() -> {
                Move aiMove = chooseMoveAI(aiDifficulty);
                if(aiMove != null) {
                    if(aiMove.isPromotion) aiMove.promotionType = PieceType.QUEEN;
                    makeMove(aiMove);
                    boardPanel.setLastMove(aiMove.r1, aiMove.c1, aiMove.r2, aiMove.c2);
                    boardPanel.repaint();
                    updateStatus();
                    updateMoveHistory();
                    checkGameState();
                }
            });
        }).start();
    }

    void updateStatus(){
        String s = "Turno: " + (turn == PlayerColor.WHITE ? "Branco" : "Preto");

        switch (gameState) {
            case CHECK:
                s += " — XEQUE!";
                break;
            case CHECKMATE:
                s = "XEQUE-MATE! Vence: " + (turn == PlayerColor.WHITE ? "Preto" : "Branco");
                break;
            case STALEMATE:
                s = "EMPATE (Rei Afogado)";
                break;
            case DRAW:
                s = "EMPATE";
                break;
        }

        statusLabel.setText(s);
    }

    void updateMoveHistory() {
        moveHistoryArea.setText("");
        for (int i = 0; i < history.size(); i++) {
            Move move = history.get(i);
            if (i % 2 == 0) {
                moveHistoryArea.append(((i / 2) + 1) + ". " + move.toAlgebraicNotation() + " ");
            } else {
                moveHistoryArea.append(move.toAlgebraicNotation() + "\n");
            }
        }
        moveHistoryArea.setCaretPosition(moveHistoryArea.getDocument().getLength());
    }

    void repaintLater(){
        SwingUtilities.invokeLater(()->{
            boardPanel.repaint();
            updateStatus();
        });
    }

    class BoardPanel extends JPanel implements MouseListener {
        int tileSize;
        int selR=-1, selC=-1;
        List<Move> possibleMoves = new ArrayList<>();
        int lastMoveR1 = -1, lastMoveC1 = -1, lastMoveR2 = -1, lastMoveC2 = -1;

        BoardPanel(){
            this.addMouseListener(this);
            setBackground(new Color(50, 50, 50));
        }

        void clearSelection(){
            selR=-1;
            selC=-1;
            possibleMoves.clear();
        }

        void setLastMove(int r1, int c1, int r2, int c2) {
            lastMoveR1 = r1;
            lastMoveC1 = c1;
            lastMoveR2 = r2;
            lastMoveC2 = c2;
        }

        @Override
        public void paintComponent(Graphics g){
            super.paintComponent(g);
            int w = getWidth(), h = getHeight();
            tileSize = Math.min(w/8, h/8);
            int boardW = tileSize*8, boardH = tileSize*8;
            int x0 = (w-boardW)/2, y0 = (h-boardH)/2;

            // Tabuleiro
            for(int r=0;r<8;r++) for(int c=0;c<8;c++){
                boolean light = (r+c)%2==0;
                g.setColor(light ? WHITE_SQUARE_COLOR : BLACK_SQUARE_COLOR);
                g.fillRect(x0+c*tileSize, y0+r*tileSize, tileSize, tileSize);
            }

            // Último movimento
            if (lastMoveR1 != -1) {
                g.setColor(LAST_MOVE_COLOR);
                g.fillRect(x0 + lastMoveC1*tileSize, y0 + lastMoveR1*tileSize, tileSize, tileSize);
                g.fillRect(x0 + lastMoveC2*tileSize, y0 + lastMoveR2*tileSize, tileSize, tileSize);
            }

            // Movimentos possíveis
            for(Move m : possibleMoves) {
                g.setColor(POSSIBLE_MOVE_COLOR);
                g.fillRect(x0 + m.c2*tileSize, y0 + m.r2*tileSize, tileSize, tileSize);
            }

            // Seleção
            if(selR != -1) {
                g.setColor(HIGHLIGHT_COLOR);
                g.fillRect(x0 + selC*tileSize, y0 + selR*tileSize, tileSize, tileSize);
            }

            // Rei em xeque
            if (isKingInCheck(turn)) {
                int[] kingPos = findKing(turn);
                if (kingPos != null) {
                    g.setColor(CHECK_COLOR);
                    g.fillRect(x0 + kingPos[1]*tileSize, y0 + kingPos[0]*tileSize, tileSize, tileSize);
                }
            }

            // Peças
            for(int r=0;r<8;r++) for(int c=0;c<8;c++){
                Piece p = board[r][c];
                if(p==null) continue;
                int x = x0 + c*tileSize, y = y0 + r*tileSize;
                drawPiece(g,p,x,y,tileSize,tileSize);
            }

            // Coordenadas do tabuleiro
            g.setColor(Color.BLACK);
            g.setFont(new Font("Arial", Font.PLAIN, 12));
            for (int i = 0; i < 8; i++) {
                // File letters (a-h)
                g.drawString(String.valueOf((char)('a' + i)), x0 + i * tileSize + tileSize - 12, y0 + boardH + 15);
                // Rank numbers (1-8)
                g.drawString(String.valueOf(8 - i), x0 - 10, y0 + i * tileSize + tileSize - 5);
            }
        }

        void drawPiece(Graphics g, Piece p, int x, int y, int w, int h){
            if(imagesLoaded && images.containsKey((p.color==PlayerColor.WHITE?"white_":"black_") + keyForType(p.type))){
                Image img = images.get((p.color==PlayerColor.WHITE?"white_":"black_") + keyForType(p.type));
                if(img != null) {
                    int imgWidth = img.getWidth(null);
                    int imgHeight = img.getHeight(null);
                    int xOffset = (w - imgWidth) / 2;
                    int yOffset = (h - imgHeight) / 2;
                    g.drawImage(img, x + xOffset, y + yOffset, this);
                    return;
                }
            }

            // Fallback para Unicode
            drawUnicodePiece(g, p, x, y, w, h);
        }

        String keyForType(PieceType t){
            switch(t){
                case PAWN: return "pawn";
                case ROOK: return "rook";
                case KNIGHT: return "knight";
                case BISHOP: return "bishop";
                case QUEEN: return "queen";
                case KING: return "king";
            }
            return "?";
        }

        void drawUnicodePiece(Graphics g, Piece p, int x, int y, int w, int h){
            String pieceKey = (p.color == PlayerColor.WHITE ? "white_" : "black_") + keyForType(p.type);
            String symbol = unicodePieces.get(pieceKey);

            if (symbol != null) {
                g.setFont(new Font("Segoe UI Symbol", Font.PLAIN, w * 3 / 4));
                FontMetrics metrics = g.getFontMetrics();

                int textWidth = metrics.stringWidth(symbol);
                int textHeight = metrics.getHeight();

                int xPos = x + (w - textWidth) / 2;
                int yPos = y + ((h - textHeight) / 2) + metrics.getAscent();

                // Cor correta para as peças
                if (p.color == PlayerColor.WHITE) {
                    g.setColor(WHITE_PIECE_COLOR);
                } else {
                    g.setColor(BLACK_PIECE_COLOR);
                }

                g.drawString(symbol, xPos, yPos);
            }
        }

        @Override
        public void mouseClicked(MouseEvent e){
            if (gameOver) return;

            int w = getWidth(), h = getHeight();
            int tile = Math.min(w/8, h/8);
            int boardW = tile*8, boardH = tile*8;
            int x0 = (w-boardW)/2, y0 = (h-boardH)/2;
            int mx = e.getX(), my = e.getY();
            if(mx < x0 || mx > x0+boardW || my < y0 || my > y0+boardH) return;
            int c = (mx - x0) / tile; int r = (my - y0) / tile;
            handleClick(r,c);
        }

        void handleClick(int r,int c){
            boolean currentHuman = (gameMode == 0) ||
                    (gameMode == 1 && turn != aiColor);

            if(!currentHuman) return;

            if(selR==-1){
                if(board[r][c]==null) return;
                if(board[r][c].color != turn) return;
                selR=r; selC=c;
                possibleMoves = generateLegalMovesForPiece(r, c);
                repaint();
            } else {
                if(selR==r && selC==c){
                    clearSelection();
                    repaint();
                    return;
                }

                Move chosen = null;
                for(Move m: possibleMoves) {
                    if(m.r1==selR && m.c1==selC && m.r2==r && m.c2==c) {
                        chosen = m; break;
                    }
                }

                if(chosen==null){
                    if(board[r][c]!=null && board[r][c].color==turn){
                        selR=r; selC=c;
                        possibleMoves = generateLegalMovesForPiece(r, c);
                        repaint();
                        return;
                    }
                    return;
                }

                if(chosen.isPromotion){
                    PieceType pt = askPromotion();
                    if(pt!=null) chosen.promotionType=pt;
                }

                makeMove(chosen);
                clearSelection();
                setLastMove(chosen.r1, chosen.c1, chosen.r2, chosen.c2);
                repaint();
                updateStatus();
                updateMoveHistory();

                // Verificar se o jogo terminou
                checkGameState();

                // Se não terminou e é modo IA, fazer movimento da IA
                if (!gameOver && gameMode == 1 && turn == aiColor) {
                    makeAIMove();
                }
            }
        }

        PieceType askPromotion(){
            String[] opts={"Rainha","Torre","Bispo","Cavalo"};
            int r = JOptionPane.showOptionDialog(frame, "Escolha peça para promoção:", "Promoção",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
            if(r==0) return PieceType.QUEEN;
            if(r==1) return PieceType.ROOK;
            if(r==2) return PieceType.BISHOP;
            if(r==3) return PieceType.KNIGHT;
            return PieceType.QUEEN;
        }

        public void mousePressed(MouseEvent e){}
        public void mouseReleased(MouseEvent e){}
        public void mouseEntered(MouseEvent e){}
        public void mouseExited(MouseEvent e){}
    }

    // ---------------------- Lógica do Jogo ----------------------

    // Função para gerar movimentos legais para uma peça
    List<Move> generateLegalMovesForPiece(int r, int c) {
        List<Move> moves = generateMovesForPiece(r, c);
        Iterator<Move> it = moves.iterator();
        while(it.hasNext()) {
            Move m = it.next();
            makeMove(m);
            boolean inCheck = isKingInCheck(turn);
            undoMove();
            if(inCheck) {
                it.remove();
            }
        }
        return moves;
    }

    // Gerar todos os movimentos legais para um jogador
    List<Move> generateLegalMoves(PlayerColor forColor) {
        List<Move> moves = new ArrayList<>();
        for(int r=0; r<8; r++) {
            for(int c=0; c<8; c++) {
                Piece p = board[r][c];
                if(p != null && p.color == forColor) {
                    moves.addAll(generateLegalMovesForPiece(r, c));
                }
            }
        }
        return moves;
    }

    // Funções auxiliares
    static String coordToAlg(int r,int c){
        char file=(char)('a'+c);
        char rank=(char)('1'+(7-r));
        return ""+file+rank;
    }

    static int[] algToCoord(String s){
        if(s==null||s.length()<2) return null;
        int c=s.charAt(0)-'a';
        int r=7-(s.charAt(1)-'1');
        if(r<0||r>7||c<0||c>7) return null;
        return new int[]{r,c};
    }

    boolean inBounds(int r,int c){
        return r>=0 && r<8 && c>=0 && c<8;
    }

    List<Move> generateMovesForPiece(int r,int c){
        Piece p=board[r][c];
        List<Move> moves=new ArrayList<>();
        if(p==null) return moves;
        switch(p.type){
            case PAWN: moves.addAll(generatePawnMoves(r,c,p)); break;
            case KNIGHT: moves.addAll(generateKnightMoves(r,c,p)); break;
            case BISHOP: moves.addAll(generateSlidingMoves(r,c,p,new int[][]{{1,1},{1,-1},{-1,1},{-1,-1}})); break;
            case ROOK: moves.addAll(generateSlidingMoves(r,c,p,new int[][]{{1,0},{-1,0},{0,1},{0,-1}})); break;
            case QUEEN: moves.addAll(generateSlidingMoves(r,c,p,new int[][]{{1,1},{1,-1},{-1,1},{-1,-1},{1,0},{-1,0},{0,1},{0,-1}})); break;
            case KING: moves.addAll(generateKingMoves(r,c,p)); break;
        }
        return moves;
    }

    List<Move> generatePawnMoves(int r,int c, Piece p){
        List<Move> moves=new ArrayList<>();
        int dir = p.color==PlayerColor.WHITE? -1:1;
        int startRow = p.color==PlayerColor.WHITE?6:1;

        // Movimento para frente
            if(inBounds(r+dir, c) && board[r+dir][c]==null){
            Move m=new Move(r,c,r+dir,c);
            if(r+dir==0 || r+dir==7) m.isPromotion=true;
            moves.add(m);

            // Movimento duplo inicial
            if(r==startRow && inBounds(r+2*dir, c) && board[r+2*dir][c]==null && board[r+dir][c]==null){
                moves.add(new Move(r,c,r+2*dir,c));
            }
        }

        // Capturas
        for(int dc=-1; dc<=1; dc+=2){
            if(inBounds(r+dir, c+dc)){
                if(board[r+dir][c+dc]!=null && board[r+dir][c+dc].color!=p.color){
                    Move m=new Move(r,c,r+dir,c+dc);
                    if(r+dir==0 || r+dir==7) m.isPromotion=true;
                    moves.add(m);
                }
                // Captura en passant
                else if(enPassantTarget != null && enPassantTarget[0]==r+dir && enPassantTarget[1]==c+dc){
                    Move m=new Move(r,c,r+dir,c+dc);
                    m.isEnPassant=true;
                    m.captured=board[r][c+dc];
                    moves.add(m);
                }
            }
        }
        return moves;
    }

    List<Move> generateKnightMoves(int r,int c, Piece p){
        List<Move> moves=new ArrayList<>();
        int[][] jumps={{2,1},{2,-1},{-2,1},{-2,-1},{1,2},{1,-2},{-1,2},{-1,-2}};
        for(int[] jump:jumps){
            int nr=r+jump[0], nc=c+jump[1];
            if(inBounds(nr,nc) && (board[nr][nc]==null || board[nr][nc].color!=p.color)){
                Move m=new Move(r,c,nr,nc);
                m.captured=board[nr][nc];
                moves.add(m);
            }
        }
        return moves;
    }

    List<Move> generateSlidingMoves(int r,int c, Piece p, int[][] directions){
        List<Move> moves=new ArrayList<>();
        for(int[] dir:directions){
            int nr=r+dir[0], nc=c+dir[1];
            while(inBounds(nr,nc)){
                if(board[nr][nc]==null){
                    moves.add(new Move(r,c,nr,nc));
                } else {
                    if(board[nr][nc].color!=p.color){
                        Move m=new Move(r,c,nr,nc);
                        m.captured=board[nr][nc];
                        moves.add(m);
                    }
                    break;
                }
                nr+=dir[0]; nc+=dir[1];
            }
        }
        return moves;
    }

    List<Move> generateKingMoves(int r,int c, Piece p){
        List<Move> moves=new ArrayList<>();
        for(int dr=-1;dr<=1;dr++){
            for(int dc=-1;dc<=1;dc++){
                if(dr==0 && dc==0) continue;
                int nr=r+dr, nc=c+dc;
                if(inBounds(nr,nc) && (board[nr][nc]==null || board[nr][nc].color!=p.color)){
                    Move m=new Move(r,c,nr,nc);
                    m.captured=board[nr][nc];
                    moves.add(m);
                }
            }
        }

        // Roque
        if(!p.hasMoved && !isKingInCheck(p.color)){
            // Roque pequeno (lado do rei)
            if(canCastle(r, c, true)){
                Move m = new Move(r,c,r,c+2);
                m.isCastling = true;
                moves.add(m);
            }
            // Roque grande (lado da rainha)
            if(canCastle(r, c, false)){
                Move m = new Move(r,c,r,c-2);
                m.isCastling = true;
                moves.add(m);
            }
        }
        return moves;
    }

    boolean canCastle(int r,int c, boolean kingside){
        int rookCol = kingside ? 7 : 0;
        Piece rook = board[r][rookCol];
        Piece king = board[r][c];

        if(rook==null || rook.type!=PieceType.ROOK || rook.hasMoved) return false;
        if(king==null || king.type!=PieceType.KING || king.hasMoved) return false;

        int direction = kingside ? 1 : -1;

        // Verificar se o caminho está livre
        for(int col=c+direction; kingside? col<rookCol: col>rookCol; col+=direction){
            if(board[r][col]!=null) return false;
        }

        // Verificar se o rei não passa por casas atacadas
        for(int col=c; col!=c+(kingside?3:-3); col+=direction){
            if(isSquareAttacked(r, col, oppositeColor(king.color))) return false;
            if(col==c+(kingside?2:-2)) break;
        }

        return true;
    }

    PlayerColor oppositeColor(PlayerColor col){
        return col==PlayerColor.WHITE ? PlayerColor.BLACK : PlayerColor.WHITE;
    }

    // Encontrar a posição do rei
    int[] findKing(PlayerColor color) {
        for(int r=0; r<8; r++) {
            for(int c=0; c<8; c++) {
                if(board[r][c] != null && board[r][c].type == PieceType.KING &&
                        board[r][c].color == color) {
                    return new int[]{r, c};
                }
            }
        }
        return null;
    }

    // Verificar se uma casa está sob ataque
    boolean isSquareAttacked(int r, int c, PlayerColor byColor) {
        // Verificar por peões
        int pawnDir = byColor == PlayerColor.WHITE ? 1 : -1;
        for(int dc=-1; dc<=1; dc+=2) {
            int nr = r + pawnDir, nc = c + dc;
            if(inBounds(nr, nc) && board[nr][nc] != null &&
                    board[nr][nc].color == byColor && board[nr][nc].type == PieceType.PAWN) {
                return true;
            }
        }

        // Verificar por cavalos
        int[][] knightMoves = {{2,1},{2,-1},{-2,1},{-2,-1},{1,2},{1,-2},{-1,2},{-1,-2}};
        for(int[] move : knightMoves) {
            int nr = r + move[0], nc = c + move[1];
            if(inBounds(nr, nc) && board[nr][nc] != null &&
                    board[nr][nc].color == byColor && board[nr][nc].type == PieceType.KNIGHT) {
                return true;
            }
        }

        // Verificar por peças deslizantes (bispos, torres, rainhas)
        int[][] directions = {{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
        for(int[] dir : directions) {
            int nr = r + dir[0], nc = c + dir[1];
            while(inBounds(nr, nc)) {
                if(board[nr][nc] != null) {
                    if(board[nr][nc].color == byColor) {
                        PieceType type = board[nr][nc].type;
                        if((dir[0]==0 || dir[1]==0) && (type==PieceType.ROOK || type==PieceType.QUEEN)) {
                            return true;
                        }
                        if((dir[0]!=0 && dir[1]!=0) && (type==PieceType.BISHOP || type==PieceType.QUEEN)) {
                            return true;
                        }
                    }
                    break;
                }
                nr += dir[0]; nc += dir[1];
            }
        }

        // Verificar por rei (ataques adjacentes)
        for(int dr=-1; dr<=1; dr++) {
            for(int dc=-1; dc<=1; dc++) {
                if(dr==0 && dc==0) continue;
                int nr = r + dr, nc = c + dc;
                if(inBounds(nr, nc) && board[nr][nc] != null &&
                        board[nr][nc].color == byColor && board[nr][nc].type == PieceType.KING) {                    return true;
                }
            }
        }

        return false;
    }

    // Verificar se o rei está em xeque
    boolean isKingInCheck(PlayerColor color) {
        int[] kingPos = findKing(color);
        if(kingPos == null) return false;
        return isSquareAttacked(kingPos[0], kingPos[1], oppositeColor(color));
    }

    // Verificar estado do jogo
    void checkGameState() {
        List<Move> legalMoves = generateLegalMoves(turn);

        if(legalMoves.isEmpty()) {
            if(isKingInCheck(turn)) {
                gameState = GameState.CHECKMATE;
                gameOver = true;
                JOptionPane.showMessageDialog(frame, "XEQUE-MATE! Vence: " +
                        (turn == PlayerColor.WHITE ? "Preto" : "Branco"));
            } else {
                gameState = GameState.STALEMATE;                gameOver = true;
                JOptionPane.showMessageDialog(frame, "EMPATE (Rei Afogado)");
            }
        } else if(isKingInCheck(turn)) {
            gameState = GameState.CHECK;
        } else {
            gameState = GameState.PLAYING;
        }

        // Verificar empate por regra dos 50 movimentos
        if(halfmoveClock >= 100) { // 50 movimentos de cada lado
            gameState = GameState.DRAW;
            gameOver = true;
            JOptionPane.showMessageDialog(frame, "EMPATE (Regra dos 50 movimentos)");
        }

        // Verificar empate por repetição de posição (simplificado)
        if(history.size() >= 8) {
            int repeatCount = 0;
            Move lastMove = history.get(history.size() - 1);

            for(int i = history.size() - 3; i >= 0; i -= 2) {
                Move move = history.get(i);
                if(move.r1 == lastMove.r1 && move.c1 == lastMove.c1 &&
                        move.r2 == lastMove.r2 && move.c2 == lastMove.c2) {
                    repeatCount++;
                    if(repeatCount >= 2) {
                        gameState = GameState.DRAW;
                        gameOver = true;
                        JOptionPane.showMessageDialog(frame, "EMPATE (Repetição de posição)");
                        break;
                    }
                }
            }
        }
    }

    void makeMove(Move m){
        Piece p = board[m.r1][m.c1];
        m.captured = board[m.r2][m.c2];
        m.halfmoveClock = halfmoveClock;
        m.enPassantTarget = enPassantTarget != null ? enPassantTarget.clone() : null;


        // ... resto do código

        if(m.isCastling){
            if(m.c2 == 6) { // Roque pequeno
                board[m.r2][5] = board[m.r2][7];
                board[m.r2][7] = null;
                board[m.r2][5].hasMoved = true;
            } else if(m.c2 == 2) { // Roque grande
                board[m.r2][3] = board[m.r2][0];
                board[m.r2][0] = null;
                board[m.r2][3].hasMoved = true;
            }
        }

        // Mover a peça
        board[m.r2][m.c2] = board[m.r1][m.c1];
        board[m.r1][m.c1] = null;

        // Atualizar estado da peça
        Piece moved = board[m.r2][m.c2];
        moved.hasMoved = true;
        moved.moveCount++;

        // Promoção de peão
        if(m.isPromotion && m.promotionType != null){
            moved.type = m.promotionType;
        }

        // Configurar en passant
        enPassantTarget = null;
        if(moved.type == PieceType.PAWN && Math.abs(m.r2 - m.r1) == 2){
            enPassantTarget = new int[]{(m.r1 + m.r2) / 2, m.c1};
        }

        history.add(m);
        if(m.captured != null || moved.type == PieceType.PAWN) {            halfmoveClock = 0;
        } else {
            halfmoveClock++;
        }

        if(turn == PlayerColor.BLACK) fullmoveNumber++;
        turn = oppositeColor(turn);
    }

    void undoMove(){
        if(history.isEmpty()) return;
        Move m = history.remove(history.size()-1);
        turn = oppositeColor(turn);

        Piece moved = board[m.r2][m.c2];
        board[m.r1][m.c1] = moved;
        board[m.r2][m.c2] = m.captured;

        if(moved != null){
            moved.moveCount--;
            moved.hasMoved = moved.moveCount > 0;

            // Reverter promoção
            if(m.isPromotion && m.promotionType != null){
                moved.type = PieceType.PAWN;
            }
        }

        if(m.isEnPassant){
            board[m.r1][m.c2] = m.captured;
            board[m.r2][m.c2] = null;
        } else if(m.isCastling){
            if(m.c2 == 6){
                board[m.r2][7] = board[m.r2][5];
                board[m.r2][5] = null;
                if(board[m.r2][7] != null) board[m.r2][7].hasMoved = false;
            } else if(m.c2 == 2){
                board[m.r2][0] = board[m.r2][3];
                board[m.r2][3] = null;
                if(board[m.r2][0] != null) board[m.r2][0].hasMoved = false;
            }
        }

        halfmoveClock = m.halfmoveClock;
        enPassantTarget = m.enPassantTarget;

        if(turn == PlayerColor.WHITE) fullmoveNumber--;

        gameOver = false;
        gameState = GameState.PLAYING;
    }

    // ---------------------- IA ----------------------
    Move chooseMoveAI(int difficulty){
        List<Move> legalMoves = generateLegalMoves(turn);
        if(legalMoves.isEmpty()) return null;

        if(difficulty == 1) {
            // Movimento aleatório
            return legalMoves.get(rng.nextInt(legalMoves.size()));
        } else if(difficulty == 2) {
            // Minimax com profundidade 2
            int bestScore = Integer.MIN_VALUE;
            List<Move> bestMoves = new ArrayList<>();

            for(Move move : legalMoves) {
                makeMove(move);
                int score = -minimax(1, false, turn);
                undoMove();

                if(score > bestScore) {
                    bestScore = score;
                    bestMoves.clear();
                    bestMoves.add(move);
                } else if(score == bestScore) {
                    bestMoves.add(move);
                }
            }

            return bestMoves.get(rng.nextInt(bestMoves.size()));
        } else {
            // Alfa-Beta com profundidade 4
            return alphaBetaRoot(4);
        }
    }

    int minimax(int depth, boolean isMaximizing, PlayerColor player) {
        if(depth == 0) {
            return evaluatePosition(player);
        }

        List<Move> legalMoves = generateLegalMoves(isMaximizing ? player : oppositeColor(player));
        if(legalMoves.isEmpty()) {
            if(isKingInCheck(isMaximizing ? player : oppositeColor(player))) {
                return isMaximizing ? -10000 - depth : 10000 + depth;
            } else {
                return 0;
            }
        }

        int bestValue = isMaximizing ? Integer.MIN_VALUE : Integer.MAX_VALUE;

        for(Move move : legalMoves) {
            makeMove(move);
            int value = minimax(depth - 1, !isMaximizing, player);
            undoMove();

            if(isMaximizing) {
                bestValue = Math.max(bestValue, value);
            } else {
                bestValue = Math.min(bestValue, value);
            }
        }

        return bestValue;
    }

    Move alphaBetaRoot(int depth) {
        List<Move> legal极oves = generateLegalMoves(turn);
        int bestScore = Integer.MIN_VALUE;
        List<Move> bestMoves = new ArrayList<>();
        int alpha = Integer.MIN_VALUE;
        int beta = Integer.MAX_VALUE;
        List<Move> legalMoves = generateLegalMoves(turn);


        for(Move move : legalMoves) {
            makeMove(move);
            int score = -alphaBeta(depth-1, -beta, -alpha, turn);
            undoMove();

            if(score > bestScore) {
                bestScore = score;
                bestMoves.clear();
                bestMoves.add(move);
                alpha = Math.max(alpha, score);
            } else if(score == bestScore) {
                bestMoves.add(move);
            }
        }
        for(Move move : legalMoves) {
            makeMove(move);
            int score = -alphaBeta(depth-1, -beta, -alpha, turn);
            undoMove();

            if(score > bestScore) {
                bestScore = score;
                bestMoves.clear();
                bestMoves.add(move);
                alpha = Math.max(alpha, score);
            } else if(score == bestScore) {
                bestMoves.add(move);
            }
        }

        return bestMoves.get(rng.nextInt(bestMoves.size()));
    }

    int alphaBeta(int depth, int alpha, int beta, PlayerColor player) {
        if(depth == 0) {
            return quiescenceSearch(alpha, beta, player);
        }

        List<Move> legalMoves = generateLegalMoves(player);
        if(legalMoves.isEmpty()) {
            if(isKingInCheck(player)) {
                return -10000 - depth;
            } else {
                return 0;
            }
        }

        // Ordenar movimentos (heurística simples)
        legalMoves.sort((m1, m2) -> {
            int score1 = (m1.captured != null ? pieceValues.get(m1.captured.type) * 10 : 0);
            int score2 = (m2.captured != null ? pieceValues.get(m2.captured.type) * 10 : 0);
            return score2 - score1;
        });

        for(Move move : legalMoves) {
            makeMove(move);
            int score = -alphaBeta(depth-1, -beta, -alpha, player);
            undoMove();

            if(score >= beta) {
                return beta;
            }
            if(score > alpha) {
                alpha = score;
            }
        }
        return alpha;
    }

    int quiescenceSearch(int alpha, int beta, PlayerColor player) {
        int standPat = evaluatePosition(player);

        if(standPat >= beta) {
            return beta;
        }
        if(alpha < standPat) {
            alpha = standPat;
        }

        // Gerar apenas movimentos de captura
        List<Move> captureMoves = new ArrayList<>();
        for(int r=0; r<8; r++) {
            for(int c=0; c<8; c++) {
                Piece p = board[r][c];
                if(p != null && p.color == player) {
                    List<Move> moves = generateMovesForPiece(r, c);
                    for(Move move : moves) {
                        if(move.captured != null) {
                            captureMoves.add(move);
                        }
                    }
                }
            }
        }

        // Ordenar capturas por valor (capturas valiosas primeiro)
        captureMoves.sort((m1, m2) -> {
            int score1 = m1.captured != null ? pieceValues.get(m1.captured.type) : 0;
            int score2 = m2.captured != null ? pieceValues.get(m2.captured.type) : 0;
            return score2 - score1;
        });

        for(Move move : captureMoves) {
            makeMove(move);
            int score = -quiescenceSearch(-beta, -alpha, player);
            undoMove();

            if(score >= beta) {
                return beta;
            }
            if(score > alpha) {
                alpha = score;
            }
        }

        return alpha;
    }

    int evaluatePosition(PlayerColor player) {
        int score = 0;

        // Avaliação material e posicional
        for(int r=0; r<8; r++) {
            for(int c=0; c<8; c++) {
                Piece p = board[r][c];
                if(p != null) {
                    int pieceValue = pieceValues.get(p.type);
                    int positionalValue = getPositionalValue(p, r, c);

                    if(p.color == player) {
                        score += pieceValue + positionalValue;
                    } else {
                        score -= pieceValue + positionalValue;
                    }
                }
            }
        }

        // Avaliação de mobilidade
        int mobility = generateLegalMoves(player).size() - generateLegalMoves(oppositeColor(player)).size();
        score += mobility * 5;

        // Avaliação de segurança do rei
        score += evaluateKingSafety(player);
        score -= evaluateKingSafety(oppositeColor(player));

        // Avaliação de estrutura de peões
        score += evaluatePawnStructure(player);
        score -= evaluatePawnStructure(oppositeColor(player));

        return score;
    }

    int getPositionalValue(Piece p, int r, int c) {
        // Ajustar coordenadas para a perspectiva da peça
        int evalR = p.color == PlayerColor.WHITE ? 7 - r : r;
        int evalC = p.color == PlayerColor.WHITE ? c : 7 - c;

        switch(p.type) {
            case PAWN: return pawnPositionValues[evalR][evalC];
            case KNIGHT: return knightPositionValues[evalR][evalC];
            case BISHOP: return bishopPositionValues[evalR][evalC];
            case ROOK: return rookPositionValues[evalR][evalC];
            case QUEEN: return queenPositionValues[evalR][evalC];
            case KING:
                // Fim de jogo - rei mais ativo
                if (isEndgame()) {
                    return Math.abs(4 - evalR) + Math.abs(4 - evalC);
                } else {
                    return kingPositionValues[evalR][evalC];
                }
            default: return 0;
        }
    }

    boolean isEndgame() {
        int queenCount = 0;
        int minorPieceCount = 0;

        for(int r=0; r<8; r++) {
            for(int c=0; c<8; c++) {
                Piece p = board[r][c];
                if(p != null && p.type == PieceType.QUEEN) {
                    queenCount++;
                } else if(p != null && (p.type == PieceType.BISHOP || p.type == PieceType.KNIGHT)) {
                    minorPieceCount++;
                }
            }
        }

        return queenCount == 0 || (queenCount == 1 && minorPieceCount <= 2);
    }

    int evaluateKingSafety(PlayerColor player) {
        int[] kingPos = findKing(player);
        if(kingPos == null) return 0;

        int safety = 0;

        // Penalizar se o rei não tem peões em frente
        int pawnShield = 0;
        int dir = player == PlayerColor.WHITE ? -1 : 1;

        for(int dc=-1; dc<=1; dc++) {
            if(inBounds(kingPos[0] + dir, kingPos[1] + dc)) {
                Piece p = board[kingPos[0] + dir][kingPos[1] + dc];
                if(p != null && p.color == player && p.type == PieceType.PAWN) {
                    pawnShield++;
                }
            }
        }

        safety += pawnShield * 15;

        // Penalizar se o rei está em coluna aberta
        boolean openFile = true;
        for(int r=0; r<8; r++) {
            if(r != kingPos[0]) {
                Piece p = board[r][kingPos[1]];
                if(p != null && p.type == PieceType.ROOK) {
                    openFile = false;
                    break;
                }
            }
        }

        if(openFile) safety -= 20;

        return safety;
    }

    int evaluatePawnStructure(PlayerColor player) {
        int score = 0;

        // Peões passados
        for(int c=0; c<8; c++) {
            for(int r=0; r<8; r++) {
                Piece p = board[r][c];
                if(p != null && p.color == player && p.type == PieceType.PAWN) {
                    if(isPassedPawn(r, c, player)) {
                        score += 20;

                        // Bônus adicional para peões passados avançados
                        int advance = player == PlayerColor.WHITE ? 7 - r : r;
                        score += advance * 5;
                    }

                    // Penalizar peões dobrados
                    if(isDoubledPawn(r, c, player)) {
                        score -= 15;
                    }

                    // Penalizar peões isolados
                    if(isIsolatedPawn(r, c, player)) {
                        score -= 10;
                    }
                }
            }
        }

        return score;
    }

    boolean isPassedPawn(int r, int c, PlayerColor player) {
        int dir = player == PlayerColor.WHITE ? -1 : 1;
        int startRow = player == PlayerColor.WHITE ? r : 7 - r;

        // Verificar se não há peões inimigos na frente ou nas colunas adjacentes
        for(int nr = r + dir; inBounds(nr, 0); nr += dir) {
            for(int dc = -1; dc <= 1; dc++) {
                if(inBounds(nr, c + dc)) {
                    Piece p = board[nr][c + dc];
                    if(p != null && p.color != player && p.type == PieceType.PAWN) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    boolean isDoubledPawn(int r, int c, PlayerColor player) {
        for(int nr=0; nr<8; nr++) {
            if(nr != r) {
                Piece p = board[nr][c];
                if(p != null && p.color == player && p.type == PieceType.PAWN) {
                    return true;
                }
            }
        }
        return false;
    }

    boolean isIsolatedPawn(int r, int c, PlayerColor player) {
        // Verificar colunas adjacentes
        for(int dc=-1; dc<=1; dc+=2) {
            if(inBounds(0, c+dc)) {
                for(int nr=0; nr<8; nr++) {
                    Piece p = board[nr][c+dc];
                    if(p != null && p.color == player && p.type == PieceType.PAWN) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    // ---------------------- Salvamento e Carregamento ----------------------
    void saveGame() {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Salvar Jogo");

        if (fileChooser.showSaveDialog(frame) == JFileChooser.APPROVE_OPTION) {            File file = fileChooser.getSelectedFile();
            if (!file.getName().toLowerCase().endsWith(".chess")) {
                file = new File(file.getAbsolutePath() + ".chess");
            }

            try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(file))) {
                // Salvar estado do tabuleiro
                oos.writeObject(board);
                oos.writeObject(turn);
                oos.writeObject(history);
                oos.writeObject(enPassantTarget);
                oos.writeInt(halfmoveClock);
                oos.writeInt(fullmoveNumber);
                oos.writeInt(gameMode);
                oos.writeInt(aiDifficulty);
                oos.writeObject(aiColor);

                JOptionPane.showMessageDialog(frame, "Jogo salvo com sucesso!");
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(frame, "Erro ao salvar o jogo: " + ex.getMessage(),
                        "Erro", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    void loadGame() {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Carregar Jogo");

        if (fileChooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
            File file = fileChooser.getSelectedFile();

            try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(file))) {
                // Carregar estado do tabuleiro
                board = (Piece[][]) ois.readObject();
                turn = (PlayerColor) ois.readObject();
                history = (List<Move>) ois.readObject();
                enPassantTarget = (int[]) ois.readObject();
                halfmoveClock = ois.readInt();
                fullmoveNumber = ois.readInt();
                gameMode = ois.readInt();
                aiDifficulty = ois.readInt();
                aiColor = (PlayerColor) ois.readObject();

                gameOver = false;
                gameState = GameState.PLAYING;

                createAndShowGUI();
                JOptionPane.showMessageDialog(frame, "Jogo carregado com sucesso!");
            } catch (IOException | ClassNotFoundException ex) {
                JOptionPane.showMessageDialog(frame, "Erro ao carregar o jogo: " + ex.getMessage(),
                        "Erro", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    public static void main(String[] args){
        SwingUtilities.invokeLater(() -> {
            new Main();
        });
    }

}