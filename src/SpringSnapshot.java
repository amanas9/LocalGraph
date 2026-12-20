import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static java.nio.file.Files.*;

/** Read-only random access adjacency lists for one immutable public revision. */
class SpringSnapshot {
    static final int MAGIC=0x4c473031;
    static Path location(String scope){
        return Path.of(System.getProperty("graph.home","."),"target","snapshots",scope+".bin");
    }
    record Node(String name,String file,int line,List<Integer> up,List<Integer> down,List<Integer> refs){}
    static void write(String scope,List<Node> nodes)throws Exception{
        var file=location(scope);
        var temp=createTempFile(createDirectories(file.getParent()),"building",".tmp");
        try(var out=new RandomAccessFile(temp.toFile(),"rw")){
            out.writeInt(MAGIC);
            out.writeUTF(scope);
            out.writeInt(nodes.size());
            long table=out.getFilePointer();
            out.seek(table+4L*nodes.size());
            int[] offsets=new int[nodes.size()];
            for(int i=0;i<nodes.size();i++){
                offsets[i]=Math.toIntExact(out.getFilePointer());
                var n=nodes.get(i);
                out.writeUTF(n.name());out.writeUTF(n.file());out.writeInt(n.line());
                for(var group:List.of(n.up(),n.down(),n.refs())){
                    out.writeInt(group.size());
                    for(int value:group)out.writeInt(value);
                }
            }
            out.seek(table);
            for(int offset:offsets)out.writeInt(offset);
            out.getFD().sync();
        }
        move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    final ByteBuffer buf;
    final int size,table;
    SpringSnapshot(String scope)throws Exception{
        try(var ch=FileChannel.open(location(scope),StandardOpenOption.READ)){
            buf=ch.map(FileChannel.MapMode.READ_ONLY,0,ch.size());
        }
        if(buf.getInt()!=MAGIC||!string(buf).equals(scope))throw new IOException("Wrong snapshot");
        size=buf.getInt();table=buf.position();
    }
    static String string(ByteBuffer in){
        int size=Short.toUnsignedInt(in.getShort());
        byte[] b=new byte[size];in.get(b);
        return new String(b,StandardCharsets.UTF_8);
    }
    ByteBuffer at(int i){return buf.duplicate().position(buf.getInt(table+4*i));}
    int find(String name){
        int l=0,h=size;
        while(l<h){
            int mid=(l+h)>>>1;
            if(string(at(mid)).compareTo(name)<0)l=mid+1;else h=mid;
        }
        if(l==size||!string(at(l)).equals(name))return -1;
        return l+1<size&&string(at(l+1)).equals(name)?-2:l;
    }
    static int[] group(ByteBuffer record,int index){
        for(int i=0;i<index;i++){
            int count=record.getInt();
            record.position(record.position()+count*4);
        }
        int[] data=new int[record.getInt()];
        record.asIntBuffer().get(data);
        return data;
    }
    String query(String command,boolean details){
        String[] p=SpringLocal.normalize(command).split(" ");
        int root=find(p[1]);
        if(root<0)return root==-1?"\"missing\"":"\"ambiguous\"";
        int max=p.length>2?Integer.parseInt(p[2]):1;
        var first=at(root);string(first);
        String origin=string(first);
        var result=new TreeSet<Integer>();
        var description=new ArrayList<String>();
        var seen=new BitSet(size);seen.set(root);
        var queue=new ArrayDeque<Integer>();queue.add(root);
        for(int depth=0;depth<=max&&!queue.isEmpty();depth++){
            for(int i=queue.size();i>0;i--){
                int id=queue.remove();var n=at(id);
                String name=string(n),path=string(n);int line=n.getInt();
                if(p[0].equals("references")){
                    for(int r:group(n,2)){
                        var ref=at(r);string(ref);String file=string(ref);int row=ref.getInt();
                        if(p.length<4||origin.equals(file)){
                            result.add(row);description.add(file+":"+row);
                        }
                    }
                    break;
                }
                if(depth>0&&(p.length<4||origin.equals(path))){
                    result.add(line);description.add(depth+" "+name+" "+path+":"+line);
                }
                if(depth<max)for(int edge:group(n,p[0].equals("impact")?0:1)){
                    if(!seen.get(edge)){seen.set(edge);queue.add(edge);}
                }
            }
        }
        if(description.size()>80)return "\"limit exceeded\"";
        return details?String.join("\n",description):result.toString();
    }
}
