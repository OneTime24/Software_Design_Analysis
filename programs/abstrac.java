
abstract class employee{

    public abstract void work();

    public void show(){
        System.out.println("Employee Details>.... ");
    }



}


class developer extends employee{

    @Override 
    public  void work(){
        System.out.println("EMployee working......");
    }
}

public class abstrac {
    
    public static void main(String[] args) {

        employee e=new developer();
        e.show();
        e.work();
        
    }   
}
