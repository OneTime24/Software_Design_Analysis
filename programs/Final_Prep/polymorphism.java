package Final_Prep;



class person{

    private String name;
    private int age;

    person(String name, int age){

        this.name=name;
        this.age=age;

    }


    public void display(){
        System.out.println("Name: "+name+"\nAge: "+age);
    }

}


class teacher extends person{

    private String department;

    teacher(String name, int age, String department){
        super(name,age);
        this.department=department;
    }


    @Override
    public void display(){

        super.display();
        System.out.println("Department: "+department);
    }
}

class student extends person{

    private String classed;

    student(String name, int age, String classed){
        super(name,age);
        this.classed=classed;
    }

    @Override
    public void display(){

        super.display();
        System.out.println("Class: "+classed);
    }

}




public class polymorphism {
    


    public static void main(String [] arg){

    
        person[] total={
            new student("Ali", 19, "Eleven"),
            new student("Ahmed", 12, "sixth"),
            new student("Baneen", 22, "Twelth"),

            new teacher("Sir Bilal",30,"Computer Science"),
            new teacher("Sir Sameed",36,"Computer Science"),
            new teacher("Mam Zia",29,"Humanities")
        };

        for(person p : total){

            p.display();
        }
}

}
