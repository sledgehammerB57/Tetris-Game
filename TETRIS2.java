import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.Random;

public class TETRIS2 extends JPanel implements ActionListener, KeyListener {

    private final int ROWS = 20;
    private final int COLS = 12;
    private final int CELL = 25;
    private final int EXTRA_WIDTH = 140; // space on the right for "Next Piece" box

    private Timer timer;
    private Color[][] board;
    private Tetromino current;

    // Data structures
    private SimpleQueue<Tetromino> nextPieces;         // Queue of upcoming tetrominoes
    private SimpleStack<GameState> history;            // Stack for undo
    private AVLTreeMap<Integer, Integer> scoreTable;   // AVL: linesCleared -> points

    // Score = classic Tetris score
    // points = currency for buying holes 
    private int score = 0;
    private int points = 0;

    public TETRIS2() {
        setPreferredSize(new Dimension(COLS * CELL + EXTRA_WIDTH, ROWS * CELL));
        setBackground(new Color(20, 20, 20)); // dark background

        board = new Color[ROWS][COLS];

        // Initialize DS
        nextPieces = new SimpleQueue<>();
        history = new SimpleStack<>(64);

        scoreTable = new AVLTreeMap<>();
        scoreTable.put(1, 100);
        scoreTable.put(2, 250);
        scoreTable.put(3, 450);
        scoreTable.put(4, 800);

        // Pre-fill queue and choose first piece
        for (int i = 0; i < 3; i++) {
            nextPieces.enqueue(Tetromino.random());
        }
        current = nextPieces.dequeue();

        timer = new Timer(350, this);
        timer.start();

        setFocusable(true);
        addKeyListener(this);
    }

    //  RENDERING 

    @Override
    public void paintComponent(Graphics g) {
        super.paintComponent(g);

        // draw current score and points
        g.setColor(Color.WHITE);
        g.drawString("Score: " + score + "   Points: " + points +
                     "   (B = buy block, Z = undo)", 5, 15);

        // draw grid (playfield)
        g.setColor(new Color(60, 60, 60));
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                g.drawRect(c * CELL, r * CELL, CELL, CELL);
            }
        }

        // draw placed blocks
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                if (board[r][c] != null) {
                    g.setColor(board[r][c]);
                    g.fillRect(c * CELL + 1, r * CELL + 1, CELL - 1, CELL - 1);
                }
            }
        }

        // draw current falling tetromino
        if (current != null) {
            g.setColor(current.color);
            for (Point p : current.shape) {
                int x = (current.x + p.x) * CELL;
                int y = (current.y + p.y) * CELL;
                g.fillRect(x + 1, y + 1, CELL - 1, CELL - 1);
            }
        }

        // draw Next Piece preview box on the right
        drawNextPieceBox(g);
    }

    private void drawNextPieceBox(Graphics g) {
        int playfieldWidth = COLS * CELL;
        int boxX = playfieldWidth + 10;
        int boxY = 40;
        int boxW = EXTRA_WIDTH - 20;
        int boxH = 140;

        // Label
        g.setColor(Color.WHITE);
        g.drawString("Next Piece", boxX + 10, boxY - 10);

        // Box border
        g.drawRect(boxX, boxY, boxW, boxH);

        // Get next piece from queue
        Tetromino next = nextPieces.peek();
        if (next == null) {
            g.drawString("None", boxX + 20, boxY + boxH / 2);
            return;
        }

        // Preview cell size smaller than main
        int previewCell = 15;

        // Compute bounding box of the piece's shape to center it
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (Point p : next.shape) {
            if (p.x < minX) minX = p.x;
            if (p.x > maxX) maxX = p.x;
            if (p.y < minY) minY = p.y;
            if (p.y > maxY) maxY = p.y;
        }

        int pieceW = (maxX - minX + 1) * previewCell;
        int pieceH = (maxY - minY + 1) * previewCell;

        int startX = boxX + (boxW - pieceW) / 2;
        int startY = boxY + (boxH - pieceH) / 2;

        g.setColor(next.color);
        for (Point p : next.shape) {
            int px = startX + (p.x - minX) * previewCell;
            int py = startY + (p.y - minY) * previewCell;
            g.fillRect(px + 1, py + 1, previewCell - 2, previewCell - 2);
        }
    }

    // GAME LOOP 

    @Override
    public void actionPerformed(ActionEvent e) {
        // Save state for undo (stack)
        saveState();

        if (!canMove(current, 0, 1)) {
            lockPiece();
            int cleared = clearLines();

            int gainedScore = getPoints(cleared);
            score += gainedScore;

            // Each 100 score gives 1 point (integer division)
            points += gainedScore / 100;

            // get next piece from queue, then enqueue a new random one
            if (nextPieces.isEmpty()) {
                nextPieces.enqueue(Tetromino.random());
            }
            current = nextPieces.dequeue();
            nextPieces.enqueue(Tetromino.random());

            if (!canMove(current, 0, 0)) {
                timer.stop();
                showGameOver();
            }
        } else {
            current.y++;
        }
        repaint();
    }

    private int getPoints(int lines) {
        Integer pts = scoreTable.get(lines);
        return (pts != null) ? pts : 0;
    }

    private void showGameOver() {
        UIManager.put("OptionPane.background", new Color(40, 40, 40));
        UIManager.put("Panel.background", new Color(40, 40, 40));
        UIManager.put("OptionPane.messageForeground", Color.WHITE);

        JOptionPane.showMessageDialog(
                this,
                "Game Over!\nScore: " + score + "\nPoints (unused): " + points,
                "TETRIS 2",
                JOptionPane.PLAIN_MESSAGE
        );

        System.exit(0);
    }

    private boolean canMove(Tetromino t, int dx, int dy) {
        for (Point p : t.shape) {
            int nx = t.x + p.x + dx;
            int ny = t.y + p.y + dy;

            if (nx < 0 || nx >= COLS || ny < 0 || ny >= ROWS)
                return false;

            if (board[ny][nx] != null)
                return false;
        }
        return true;
    }

    private void lockPiece() {
        for (Point p : current.shape) {
            int x = current.x + p.x;
            int y = current.y + p.y;
            board[y][x] = current.color;
        }
    }

    private int clearLines() {
        int cleared = 0;
        for (int r = 0; r < ROWS; r++) {
            boolean full = true;
            for (int c = 0; c < COLS; c++) {
                if (board[r][c] == null) {
                    full = false;
                    break;
                }
            }
            if (full) {
                cleared++;
                for (int rr = r; rr > 0; rr--) {
                    board[rr] = board[rr - 1].clone();
                }
                board[0] = new Color[COLS];
            }
        }
        return cleared;
    }

    //  BUY A BLOCK (costs 1 point)

    private void buyFillHole() {
        // Need at least 1 point
        if (points <= 0) return;

        // Search from bottom up
        for (int r = ROWS - 1; r >= 0; r--) {
            for (int c = 0; c < COLS; c++) {
                if (board[r][c] == null) {
                    // Is there any block above in this column? => hole under stack
                    boolean hasBlockAbove = false;
                    for (int rr = r - 1; rr >= 0; rr--) {
                        if (board[rr][c] != null) {
                            hasBlockAbove = true;
                            break;
                        }
                    }
                    if (hasBlockAbove) {
                        board[r][c] = Color.GRAY;
                        points--; // spend 1 point
                        repaint();
                        return; // only one cell per purchase
                    }
                }
            }
        }
        // no suitable hole found: do nothing
    }

    // INPUT

    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();

        if (code == KeyEvent.VK_LEFT && canMove(current, -1, 0))
            current.x--;
        if (code == KeyEvent.VK_RIGHT && canMove(current, 1, 0))
            current.x++;
        if (code == KeyEvent.VK_DOWN && canMove(current, 0, 1))
            current.y++;
        if (code == KeyEvent.VK_UP)
            rotate();

        // Buy & fill one unreachable hole for 1 point
        if (code == KeyEvent.VK_B)
            buyFillHole();

        // Undo last state (using stack)
        if (code == KeyEvent.VK_Z)
            undo();

        repaint();
    }

    private void rotate() {
        Point[] newShape = new Point[current.shape.length];
        for (int i = 0; i < current.shape.length; i++) {
            newShape[i] = new Point(-current.shape[i].y, current.shape[i].x);
        }

        Tetromino test = new Tetromino(newShape, current.color, current.x, current.y);
        if (canMove(test, 0, 0))
            current.shape = newShape;
    }

    @Override public void keyReleased(KeyEvent e) {}
    @Override public void keyTyped(KeyEvent e) {}

    // UNDO (STACK OF GAME STATES) 
    private void saveState() {
        if (current == null) return;
        Color[][] boardCopy = copyBoard(board);
        Tetromino pieceCopy = copyTetromino(current);
        history.push(new GameState(boardCopy, pieceCopy, score, points));
    }

    private void undo() {
        GameState prev = history.pop();
        if (prev != null) {
            this.board = prev.board;
            this.current = prev.current;
            this.score = prev.score;
            this.points = prev.points;
            repaint();
        }
    }

    private Color[][] copyBoard(Color[][] src) {
        Color[][] dst = new Color[ROWS][COLS];
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                dst[r][c] = src[r][c];
            }
        }
        return dst;
    }

    private Tetromino copyTetromino(Tetromino t) {
        Point[] shapeCopy = new Point[t.shape.length];
        for (int i = 0; i < t.shape.length; i++) {
            Point p = t.shape[i];
            shapeCopy[i] = new Point(p.x, p.y);
        }
        return new Tetromino(shapeCopy, t.color, t.x, t.y);
    }

    // MAIN METHOD

    public static void main(String[] args) {
        JFrame window = new JFrame("TETRIS 2");
        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setResizable(false);
        window.add(new TETRIS2());
        window.pack();
        window.setLocationRelativeTo(null);
        window.setVisible(true);
    }

    // TETROMINO CLASS

    static class Tetromino {
        Point[] shape;
        Color color;
        int x = 5, y = 0;

        Tetromino(Point[] shape, Color color, int x, int y) {
            this.shape = shape;
            this.color = color;
            this.x = x;
            this.y = y;
        }

        static Tetromino random() {
            Random r = new Random();
            switch (r.nextInt(4)) {
                case 0: return new Tetromino(
                        new Point[]{ new Point(0,0), new Point(1,0), new Point(0,1), new Point(1,1) },
                        new Color(255, 255, 0), 5, 0 );
                case 1: return new Tetromino(
                        new Point[]{ new Point(0,0), new Point(-1,0), new Point(1,0), new Point(2,0) },
                        new Color(0, 255, 255), 5, 0 );
                case 2: return new Tetromino(
                        new Point[]{ new Point(0,0), new Point(1,0), new Point(-1,1), new Point(0,1) },
                        new Color(0, 255, 0), 5, 0 );
                default: return new Tetromino(
                        new Point[]{ new Point(0,0), new Point(-1,0), new Point(1,0), new Point(0,1) },
                        new Color(255, 0, 255), 5, 0 );
            }
        }
    }

    // GAME STATE CLASS

    static class GameState {
        Color[][] board;
        Tetromino current;
        int score;
        int points;

        GameState(Color[][] board, Tetromino current, int score, int points) {
            this.board = board;
            this.current = current;
            this.score = score;
            this.points = points;
        }
    }

    // SINGLY LINKED LIST

    static class SinglyLinkedList<T> {
        private static class Node<E> {
            E value;
            Node<E> next;
            Node(E v) { value = v; }
        }

        private Node<T> head, tail;
        private int size;

        void addLast(T value) {
            Node<T> n = new Node<>(value);
            if (tail == null) {
                head = tail = n;
            } else {
                tail.next = n;
                tail = n;
            }
            size++;
        }

        T removeFirst() {
            if (head == null) return null;
            T v = head.value;
            head = head.next;
            if (head == null) tail = null;
            size--;
            return v;
        }

        T peekFirst() {
            return (head == null) ? null : head.value;
        }

        boolean isEmpty() { return size == 0; }

        int size() { return size; }
    }

    // QUEUE USING LINKED LIST

    static class SimpleQueue<T> {
        private SinglyLinkedList<T> list = new SinglyLinkedList<>();

        void enqueue(T value) { list.addLast(value); }

        T dequeue() { return list.removeFirst(); }

        T peek() { return list.peekFirst(); }

        boolean isEmpty() { return list.isEmpty(); }

        int size() { return list.size(); }
    }

    // STACK (ARRAY-BASED)

    static class SimpleStack<T> {
        private Object[] data;
        private int top = -1;

        SimpleStack(int capacity) {
            data = new Object[Math.max(1, capacity)];
        }

        void push(T value) {
            if (top == data.length - 1) {
                Object[] newData = new Object[data.length * 2];
                System.arraycopy(data, 0, newData, 0, data.length);
                data = newData;
            }
            data[++top] = value;
        }

        @SuppressWarnings("unchecked")
        T pop() {
            if (top < 0) return null;
            T v = (T) data[top];
            data[top] = null;
            top--;
            return v;
        }

        boolean isEmpty() { return top < 0; }
    }

    // VL TREE MAP (BALANCED BST)

    static class AVLTreeMap<K extends Comparable<K>, V> {

        private static class Node<K, V> {
            K key;
            V value;
            int height;
            Node<K, V> left, right;

            Node(K k, V v) {
                key = k;
                value = v;
                height = 1;
            }
        }

        private Node<K, V> root;

        public void put(K key, V value) {
            root = insert(root, key, value);
        }

        public V get(K key) {
            Node<K, V> n = getNode(root, key);
            return (n == null) ? null : n.value;
        }

        private Node<K, V> getNode(Node<K, V> node, K key) {
            if (node == null) return null;
            int cmp = key.compareTo(node.key);
            if (cmp == 0) return node;
            if (cmp < 0) return getNode(node.left, key);
            return getNode(node.right, key);
        }

        private Node<K, V> insert(Node<K, V> node, K key, V value) {
            if (node == null) return new Node<>(key, value);
            int cmp = key.compareTo(node.key);
            if (cmp < 0) node.left = insert(node.left, key, value);
            else if (cmp > 0) node.right = insert(node.right, key, value);
            else { node.value = value; return node; }
            updateHeight(node);
            return balance(node);
        }

        private void updateHeight(Node<K, V> n) {
            int lh = (n.left != null) ? n.left.height : 0;
            int rh = (n.right != null) ? n.right.height : 0;
            n.height = 1 + Math.max(lh, rh);
        }

        private int getBalance(Node<K, V> n) {
            if (n == null) return 0;
            int lh = (n.left != null) ? n.left.height : 0;
            int rh = (n.right != null) ? n.right.height : 0;
            return lh - rh;
        }

        private Node<K, V> balance(Node<K, V> n) {
            int bal = getBalance(n);
            if (bal > 1) {
                if (getBalance(n.left) < 0)
                    n.left = rotateLeft(n.left);
                return rotateRight(n);
            } else if (bal < -1) {
                if (getBalance(n.right) > 0)
                    n.right = rotateRight(n.right);
                return rotateLeft(n);
            }
            return n;
        }

        private Node<K, V> rotateRight(Node<K, V> y) {
            Node<K, V> x = y.left;
            Node<K, V> t2 = x.right;
            x.right = y;
            y.left = t2;
            updateHeight(y);
            updateHeight(x);
            return x;
        }

        private Node<K, V> rotateLeft(Node<K, V> x) {
            Node<K, V> y = x.right;
            Node<K, V> t2 = y.left;
            y.left = x;
            x.right = t2;
            updateHeight(x);
            updateHeight(y);
            return y;
        }
    }
}