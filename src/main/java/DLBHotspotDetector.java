import java.util.*;

public class DLBHotspotDetector implements HotspotDetector {

    //Internal DLB Node structure using a child/sibling layout.

    private class Node {
        char ch;
        Node child;
        Node sibling;
        boolean isTerminal;

        //global stats
        int freq = 0;
        int docFreq = 0;
        int beginCount = 0;
        int middleCount = 0;
        int endCount = 0;

        //helps keep track of distinct leaked passwords (docFreq)
        int lastDocId = -1;

        Node(char ch) {
            this.ch = ch;
        }
    }

    private Node root;
    private int currentDocId = 0;



    @Override
    public void addLeakedPassword(String leakedPassword, int minN, int maxN){
        if(leakedPassword == null) {
            throw new IllegalArgumentException("Leaked password cannot be null");
        }
        if(minN < 1 || maxN < minN) {
            throw new IllegalArgumentException("Invalid minimum or maximum n-gram length");
        }

        currentDocId++;
        int len = leakedPassword.length();

        //extract substrings starting at every possible i
        for(int i = 0; i < len; i++) {
            int currentLen = 0;
            Node curr = root;
            Node prev = null;

            //grow the substring char by char up to maxN
            for(int j = i; j < Math.min(len, i + maxN); j++) {
                char c = leakedPassword.charAt(j);
                currentLen++;

                //if traversing a new branch/empty trie, create node
                if(curr == null) {
                    curr = new Node(c);
                    if(prev == null) {
                        root = curr; 
                    } else {
                        prev.child = curr; 
                    }
                } else {
                    //search for the character among the siblings
                    Node sib = curr;
                    Node lastSib = null;
                    while(sib != null && sib.ch != c) {
                        lastSib = sib;
                        sib = sib.sibling;
                    }
                    //if not found, append as a new sibling
                    if(sib == null) {
                        sib = new Node(c);
                        lastSib.sibling = sib;
                    }
                    curr = sib;
                }

                //if reached a valid n-gram length, record its statistics
                if (currentLen >= minN) {
                    curr.isTerminal = true;
                    curr.freq++;
                    
                    //increment docFreq once per document
                    if(curr.lastDocId != currentDocId) {
                        curr.docFreq++;
                        curr.lastDocId = currentDocId;
                    }

                    boolean isBegin = (i == 0);
                    boolean isEnd = (j == len - 1);
                    boolean isMiddle = !isBegin && !isEnd;

                    if(isBegin) curr.beginCount++;
                    if(isEnd) curr.endCount++;
                    if(isMiddle) curr.middleCount++;
                }

                //move down the DLB tree for the next char
                prev = curr;
                curr = curr.child;
            }
        }
    }



    @Override
    public Set<Hotspot> hotspotsIn(String candidatePassword) {
        if(candidatePassword == null) {
            throw new IllegalArgumentException("Candidate password cannot be null");
        }

        //use LinkedHashMap to deduplicate results while also preserving the insertion order
        Map<String, Hotspot> foundHotspots = new LinkedHashMap<>();
        int len = candidatePassword.length();

        //try to match substrings starting at every index, 'i', in the candidate
        for(int i = 0; i < len; i++) {
            Node curr = root;
            StringBuilder ngramBuilder = new StringBuilder();

            for(int j = i; j < len; j++) {
                if(curr == null) break; 
                char c = candidatePassword.charAt(j);

                //look for the current character in the sibling chain
                Node sib = curr;
                while(sib != null && sib.ch != c) {
                    sib = sib.sibling;
                }

                //if there's no path forward, stop expanding substring (break)
                if(sib == null) {
                    break; 
                }

                curr = sib;
                ngramBuilder.append(c);

                //if the DLB marks this path as a valid hotspot, capture it
                if(curr.isTerminal) {
                    String ngram = ngramBuilder.toString();
                    boolean candBegin = (i == 0);
                    boolean candEnd = (j == len - 1);
                    boolean candMiddle = !candBegin && !candEnd;

                    if(!foundHotspots.containsKey(ngram)) {
                        //if first time seeing this hotspot in the candidate
                        Hotspot h = new Hotspot(
                            ngram, curr.freq, curr.docFreq,
                            curr.beginCount, curr.middleCount, curr.endCount,
                            candBegin, candMiddle ? 1 : 0, candEnd
                        );
                        foundHotspots.put(ngram, h);
                    } else {
                        //if hotspot already found, aggregate the candidate stats
                        Hotspot h = foundHotspots.get(ngram);
                        h.candidateAtBegin |= candBegin;
                        if (candMiddle) h.candidateMiddleCount++;
                        h.candidateAtEnd |= candEnd;
                    }
                }

                //move to children for the next character in the substring
                curr = curr.child; 
            }
        }
        return new LinkedHashSet<>(foundHotspots.values());
    }
}