package com.example.tecapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;


public class PlotView extends View {
    Paint paint = new Paint();
    double[] cn0Vals;
    Random random = new Random();
    float[] y = {200, 100, 300, 150};
    float[] z = {150,100,200,300};


    double cn0;
    String sat;
    int t_range = 10;
    Map<String, double[]> plotData;
    Map<String, Integer> colorMap = new HashMap<>();

    public int getT(){
        return t_range;
    }


    public PlotView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(Color.BLUE);
        paint.setStrokeWidth(5f);



    }
    public void setPlotData(Map<String, double[]> plotData){
        this.plotData = plotData;
    }

    public void setData(double[] input){
        this.cn0Vals = input;
    }
    int ind;
    boolean colorsSet = false;
    public void setInd(int i){
        this.ind = i;
    }




    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int width = getWidth();
        int height = getHeight();

        // Draw axes
        Paint axisPaint = new Paint();
        axisPaint.setColor(Color.BLACK);
        axisPaint.setStrokeWidth(3f);

        // X axis (horizontal at bottom)
        canvas.drawLine(50, height - 50, width - 20, height - 50, axisPaint);

        // Y axis (vertical at left)
        canvas.drawLine(50, 20, 50, height - 50, axisPaint);

        // Draw labels (optional)
        axisPaint.setTextSize(30f);
        canvas.drawText("0", 40, height - 30, axisPaint);
        canvas.drawText("Y", 10, 30, axisPaint);
        canvas.drawText("X", width - 40, height - 30, axisPaint);

        //int[] y = {10,20,30,20,10};

        float[] x = {50, 150, 250, 350};


        int index;
        /*
        for (int i = 0; i < t_range - 1; i++) {
            index = (ind + i) % (t_range - 1);
            int r = random.nextInt(256);
            int g = random.nextInt(256);
            int b = random.nextInt(256);
            paint.setColor(Color.rgb(r,g,b));
            for (Map.Entry<String,double[]> e : plotData.entrySet()) {
                canvas.drawLine(i*50, (float)((e.getValue())[index])*5, 50*(i + 1), 5*(float)(e.getValue()[index + 1]), paint);
            }
        }
        */
        if(!colorsSet) {
            for (String key : plotData.keySet()) {
                int r = random.nextInt(256);
                int g = random.nextInt(256);
                int b = random.nextInt(256);
                int c = Color.rgb(r, g, b);
                colorMap.put(key, c);
                colorsSet = true;
            }
        }



        for (Map.Entry<String,double[]> e : plotData.entrySet()) {
            if(colorMap.get(e.getKey()) != null) {
                paint.setColor(colorMap.get(e.getKey()));
            }
            else{
                paint.setColor(Color.BLUE);
            }
            for (int i = 0; i < t_range - 1; i++) {
                index = (ind + i) % (t_range - 1);
                canvas.drawLine((i + 1)*50, (float)((e.getValue())[index])*5, 50*(i + 2), 5*(float)(e.getValue()[index + 1]), paint);
            }
        }

    }
}
