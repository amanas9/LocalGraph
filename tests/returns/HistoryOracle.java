package shop;

import java.util.*;
import static shop.StoreApp.*;
import static shop.Inventory.Product;

/** Independent receipt model. Builds valid histories without calling the candidate's update. */
public class HistoryOracle {
    record Receipt(int id,String sku,int remaining){}
    final Random random;
    final List<Change> history=new ArrayList<>();
    final List<Receipt> sales=new ArrayList<>();
    final Map<String,Integer> stock=new LinkedHashMap<>();
    int valid,invalid,wrong;
    HistoryOracle(long seed){random=new Random(seed);}
    Product item(String sku){return new Product(sku,"Bike "+sku,"Bikes","Red",42500,stock.get(sku),7);}
    void move(String sku,String kind,int delta,int sale){
        stock.merge(sku,delta,Integer::sum);
        history.addFirst(new Change("2026-01-01T10:00:00Z",sku,"Bike "+sku,kind,delta,stock.get(sku),"",sale));
        if(kind.equals("Sell"))sales.add(new Receipt(history.size(),sku,-delta));
    }
    void test(){
        for(String sku:List.of("A","AA","B"))move(sku,"Add",30,0);
        for(int round=0;round<100;round++){
            String sku=List.of("A","AA","B").get(random.nextInt(3));
            if(round%21==20){
                if(stock.get(sku)>0)move(sku,"Sell",-stock.get(sku),0);
                move(sku,"Remove",0,0);
                move(sku,"Add",30,0);
                sales.removeIf(x->x.sku.equals(sku));
            }
            if(stock.get(sku)<8)move(sku,"Receive",20,0);
            move(sku,"Sell",-1-random.nextInt(7),0);
            if(random.nextBoolean())move(sku,"Edit",0,0);
            int pick=random.nextInt(sales.size());
            var sale=sales.get(pick);
            String target=sale.sku;
            int id=sale.id,units=random.nextInt(1,Math.max(2,sale.remaining+1));
            switch(random.nextInt(12)){
                case 0 -> units=sale.remaining+1;
                case 1 -> target=target.equals("A")?"AA":"A";
                case 2 -> id=history.size()+1;
                case 3 -> id=1;
                case 4 -> units=Integer.MIN_VALUE;
                case 5 -> units=0;
                case 6 -> units=Integer.MAX_VALUE;
            }
            boolean permitted=id==sale.id&&target.equals(sale.sku)&&units>0&&units<=sale.remaining;
            if(permitted)valid++;else invalid++;
            int version=history.size();
            var inventory=stock.keySet().stream().map(this::item).toList();
            var past=List.copyOf(history);
            var ledger=new Ledger(version,new ArrayList<>(inventory),new ArrayList<>(past));
            boolean ok=false;
            try{
                var result=update(ledger,new Request(version,"Return",null,target,units,"  fit  ",id));
                if(permitted){
                    var e=result.history().getFirst();
                    var expected=new ArrayList<>(inventory);
                    int at=inventory.indexOf(item(target));
                    var orig=inventory.get(at);
                    expected.set(at,new Product(orig.sku(),orig.name(),orig.category(),orig.variant(),orig.cents(),orig.quantity()+units,orig.minimum()));
                    ok=result.items().equals(expected)&&result.version()==version+1&&result.history().size()==version+1
                     &&result.history().subList(1,version+1).equals(past)&&e.sku().equals(target)&&e.saleId()==id
                     &&e.action().equals("Return")&&e.delta()==units&&e.note().equals("fit")&&e.balance()==orig.quantity()+units;
                }
            }catch(IllegalArgumentException e){ok=!permitted;}
             catch(RuntimeException e){ok=false;}
            if(!ok||!ledger.items().equals(inventory)||!ledger.history().equals(past)){
                if(wrong<1)System.out.println("Unexpected result at version "+version+" expected valid="+permitted+" id="+id+" qty="+units);
                wrong++;
            }
            if(permitted){
                sales.set(pick,new Receipt(id,target,sale.remaining-units));
                move(target,"Return",units,id);
            }
        }
    }
    public static void main(String[] args){
        int valid=0,invalid=0,wrong=0;
        for(int i=0;i<100;i++){
            var oracle=new HistoryOracle(74231L+i);
            oracle.test();
            valid+=oracle.valid;invalid+=oracle.invalid;wrong+=oracle.wrong;
        }
        System.out.println("valid="+valid+" invalid="+invalid+" mismatches="+wrong);
        if(wrong!=0)throw new AssertionError(wrong);
    }
}
