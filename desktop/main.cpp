#include <algorithm>
#include <chrono>
#include <QtWidgets>
#include "stream.hpp"
#ifdef VM_LIVE_AUDIO
#include "live.hpp"
#endif
#include <thread>
#include <fstream>
#include <atomic>
#ifdef _WIN32
#define NOMINMAX
#include <windows.h>
#endif
int main(int argc,char** argv){
 QApplication app(argc,argv);
 app.setApplicationName("VoiceMaude");app.setWindowIcon(QIcon(":/icon.png"));
 QWidget w; w.setWindowTitle("VoiceMaude Desktop");w.setMinimumSize(320,300);auto area=app.primaryScreen()->availableGeometry();w.resize(qMin(440,area.width()-40),qMin(650,area.height()-48));
 const bool dark=app.styleHints()->colorScheme()!=Qt::ColorScheme::Light;
 const QString bg=dark?"#171310":"#FDF8F4",fg=dark?"#ECE0DA":"#201A17",surface=dark?"#241E1B":"#F8EDE6",high=dark?"#2F2824":"#F2E6DE",outline=dark?"#53433C":"#D8C2B8",muted=dark?"#D8C2B8":"#53433C",primary=dark?"#FFB59A":"#8C4A2F",onPrimary=dark?"#55200D":"#FFFFFF";
 app.setStyle("Fusion");
 QPalette pal;pal.setColor(QPalette::Window,QColor(bg));pal.setColor(QPalette::WindowText,QColor(fg));pal.setColor(QPalette::Base,QColor(surface));pal.setColor(QPalette::Text,QColor(fg));pal.setColor(QPalette::Button,QColor(high));pal.setColor(QPalette::ButtonText,QColor(fg));pal.setColor(QPalette::Highlight,QColor(primary));pal.setColor(QPalette::HighlightedText,QColor(onPrimary));app.setPalette(pal);
 w.setStyleSheet(QString("QWidget{color:%2;font-size:14px} QWidget#window,QScrollArea,QWidget#body{background:%1} QScrollArea{border:0} QTabWidget::pane{border:0;background:transparent;top:0px} QTabWidget::tab-bar{alignment:center} QTabBar{background:transparent;border:0} QTabBar::tab{background:%6;color:%5;border:0;padding:10px 18px;margin:2px;border-radius:12px} QTabBar::tab:selected{background:%7;color:%8} QComboBox::drop-down{border:0;width:24px} QFrame#card{background:%3;border:1px solid %4;border-radius:16px} QComboBox QAbstractItemView{background:%6;color:%2;selection-background-color:%7;selection-color:%8} QScrollBar:vertical{background:transparent;width:8px} QScrollBar::handle:vertical{background:%4;border-radius:4px;min-height:24px} QScrollBar::add-line:vertical,QScrollBar::sub-line:vertical{height:0} QCheckBox::indicator{width:18px;height:18px} QGroupBox{background:%3;border:1px solid %4;border-radius:16px;margin-top:14px;padding:14px} QGroupBox::title{subcontrol-origin:margin;left:14px;color:%5} QPushButton,QComboBox,QLineEdit{background:%6;border:1px solid %4;border-radius:12px;padding:9px} QPushButton:hover,QComboBox:hover{border-color:%7} QPushButton:disabled{color:%5} QSlider::handle:horizontal{background:%7;width:18px;border-radius:9px;margin:-6px 0} QSlider::groove:horizontal{background:%4;height:6px;border-radius:3px} QCheckBox::indicator:checked{background:%7;border:2px solid %7;border-radius:4px} QCheckBox::indicator:unchecked{border:2px solid %5;border-radius:4px} QPushButton#activate{background:%7;color:%8;font-weight:bold;border:0;padding:12px}").arg(bg,fg,surface,outline,muted,high,primary,onPrimary));

 w.setObjectName("window");
 auto root=new QVBoxLayout(&w);root->setContentsMargins(16,12,16,12);root->setSpacing(10);
 auto header=new QHBoxLayout;auto icon=new QLabel;icon->setPixmap(QPixmap(":/icon.png").scaled(40,40,Qt::KeepAspectRatio,Qt::SmoothTransformation));header->addWidget(icon);
 auto heading=new QVBoxLayout;auto title=new QLabel("VoiceMaude");title->setStyleSheet("font-size:24px;font-weight:bold;color:"+primary);heading->addWidget(title);heading->addWidget(new QLabel("Beatrice | Native desktop"));header->addLayout(heading,1);root->addLayout(header);
 auto tabs=new QTabWidget;tabs->setDocumentMode(true);tabs->tabBar()->setExpanding(true);tabs->tabBar()->setDrawBase(false);root->addWidget(tabs,1);
 auto page=[&](QString name){auto scroll=new QScrollArea;scroll->setWidgetResizable(true);auto body=new QWidget;body->setObjectName("body");scroll->setWidget(body);auto layout=new QVBoxLayout(body);layout->setContentsMargins(10,12,10,12);layout->setSpacing(10);tabs->addTab(scroll,name);return layout;};
 auto l=page("Conversion");auto audio=l;auto advanced=page("Settings");
 auto status=new QLabel("Ready");status->setWordWrap(true);root->addWidget(status);

 auto group=new QGroupBox("Voice");auto g=new QVBoxLayout(group);auto voices=new QComboBox;
 voices->addItems({"Axel","Harper","Justus","Lina","Maelle","Malo","Noe","Quinn","Sebastien","Siwis","Skye","Solara","Tom","Tristan","Zoe"});voices->setCurrentIndex(10);g->addWidget(voices);
 auto pitch=new QSlider(Qt::Horizontal);pitch->setRange(-12,12);auto label=new QLabel;g->addWidget(label);g->addWidget(pitch);l->addWidget(group);
 std::vector<int> defaults={-1,-1,-3,6,5,-2,-5,5,-6,5,7,4,0,-4,6};
#ifdef _WIN32
 voices->clear();defaults.clear();
 QDir voiceDir(QDir(QCoreApplication::applicationDirPath()).filePath("voices"));
 for(const auto& file:voiceDir.entryInfoList({"*.dll"},QDir::Files,QDir::Name)){
  auto h=LoadLibraryExW(reinterpret_cast<LPCWSTR>(file.absoluteFilePath().utf16()),nullptr,LOAD_LIBRARY_AS_DATAFILE|LOAD_LIBRARY_AS_IMAGE_RESOURCE);
  if(!h)continue;auto r=FindResourceW(h,MAKEINTRESOURCEW(102),MAKEINTRESOURCEW(10));auto d=r?LoadResource(h,r):nullptr;auto ptr=d?LockResource(d):nullptr;
  if(ptr){auto parts=QString::fromUtf8(static_cast<const char*>(ptr),SizeofResource(h,r)).split('\n');bool ok=false;int pitch=parts.size()>1?parts[1].trimmed().toInt(&ok):0;if(ok&&pitch>=-12&&pitch<=12&&!parts[0].trimmed().isEmpty()){voices->addItem(parts[0].trimmed(),file.absoluteFilePath());defaults.push_back(pitch);}}
  FreeLibrary(h);
 }
 voices->setCurrentIndex(qMax(0,voices->findText("Skye")));
#endif
 auto update=[&]{if(voices->currentIndex()<0){label->setText("No voices installed");return;}label->setText(QString("Pitch: %1 | effective: %2 st").arg(pitch->value()).arg(std::clamp(pitch->value()+defaults[voices->currentIndex()],-12,12)));};
 QObject::connect(pitch,&QSlider::valueChanged,&w,update);QObject::connect(voices,&QComboBox::currentIndexChanged,&w,update);update();
 auto models=new QLineEdit;models->setPlaceholderText("Native model directory");auto bundled=QDir(QCoreApplication::applicationDirPath()).absoluteFilePath("../models");if(QFileInfo::exists(bundled+"/phone.weights"))models->setText(QDir::cleanPath(bundled));
#ifndef _WIN32
 advanced->addWidget(new QLabel("Model directory"));
#endif
advanced->addWidget(models);
 auto browse=new QPushButton("Select model directory");advanced->addWidget(browse);
#ifdef _WIN32
 models->hide();browse->hide();
#endif
 QObject::connect(browse,&QPushButton::clicked,&w,[&]{auto d=QFileDialog::getExistingDirectory(&w);if(!d.isEmpty())models->setText(d);});
 auto run=new QPushButton("Convert raw PCM file");advanced->addWidget(run);
 QThread* worker=nullptr;
 auto joinWorker=[&]{if(worker){worker->wait();delete worker;worker=nullptr;}};
 std::atomic<bool> stop{false};
#ifdef VM_LIVE_AUDIO
 #ifdef _WIN32
 auto source=new QComboBox;source->addItem("Default microphone",QString());for(const auto& d:QMediaDevices::audioInputs())source->addItem(d.description());audio->addWidget(new QLabel("Microphone"));audio->addWidget(source);
 auto sink=new QComboBox;sink->addItem("Default output",QString());for(const auto& d:QMediaDevices::audioOutputs())sink->addItem(d.description());audio->addWidget(new QLabel("Output / virtual cable"));audio->addWidget(sink);
#else
 auto source=new QLineEdit;source->setPlaceholderText("Default microphone (PulseAudio source)");audio->addWidget(new QLabel("Microphone"));audio->addWidget(source);
 auto sink=new QLineEdit;sink->setPlaceholderText("Default output (PulseAudio sink)");audio->addWidget(new QLabel("Output / virtual cable"));audio->addWidget(sink);
#endif
 auto enhance=new QCheckBox("Source enhancement");enhance->setChecked(true);audio->addWidget(enhance);
 auto pre=new QCheckBox("RNNoise input");pre->setChecked(true);auto noiseRow=new QHBoxLayout;noiseRow->addWidget(pre,1);
 auto post=new QCheckBox("RNNoise output");noiseRow->addWidget(post,1);audio->addLayout(noiseRow);
 QSettings prefs("VoiceMaude","Desktop");
 auto range=[&](QVBoxLayout* layout,QString name,QString key,int min,int max,int def){auto caption=new QLabel;auto slider=new QSlider(Qt::Horizontal);slider->setRange(min,max);slider->setValue(prefs.value(key,def).toInt());auto update=[=,&prefs](int v){caption->setText(name+": "+QString::number(v));prefs.setValue(key,v);};QObject::connect(slider,&QSlider::valueChanged,&w,update);update(slider->value());layout->addWidget(caption);layout->addWidget(slider);return slider;};
 auto gains=new QHBoxLayout;auto leftGain=new QVBoxLayout;auto rightGain=new QVBoxLayout;gains->addLayout(leftGain,1);gains->addLayout(rightGain,1);audio->addLayout(gains);auto ig=range(leftGain,"Input gain (%)","inputGain",0,200,100),og=range(rightGain,"Output gain (%)","outputGain",0,200,80);
 auto ps=range(advanced,"RNNoise input strength (%)","preStrength",0,100,100),qs=range(advanced,"RNNoise output strength (%)","postStrength",0,100,70);
 auto buf=range(advanced,"Audio buffer (ms)","buffer",40,350,350);
 auto live=new QPushButton("Start microphone");live->setObjectName("activate");root->addWidget(live);l->addStretch();advanced->addStretch();
 QObject::connect(live,&QPushButton::clicked,&w,[&]{
 if(live->text()=="Stop microphone"){stop=true;live->setEnabled(false);return;}
 joinWorker();stop=false;run->setEnabled(false);live->setText("Stop microphone");
 auto path=models->text().toStdString();int speaker=voices->currentIndex(),shift=std::clamp(pitch->value()+defaults[speaker],-12,12);
#ifdef _WIN32
 path=voices->currentData().toString().toStdString();speaker=-1;
#endif
bool a=pre->isChecked(),b=post->isChecked(),e=enhance->isChecked();float p=ps->value()/100.f,q=qs->value()/100.f,i=ig->value()/100.f,o=og->value()/100.f;int ms=buf->value(); 
#ifdef _WIN32
 auto src=source->currentIndex()?source->currentText().toStdString():std::string{},dst=sink->currentIndex()?sink->currentText().toStdString():std::string{};
#else
 auto src=source->text().toStdString(),dst=sink->text().toStdString();
#endif

 worker=QThread::create([&,path,speaker,shift,a,b,e,src,dst,p,q,i,o,ms]{QString msg="Stopped";try{liveAudio(path,speaker,shift,a,b,e,p,q,i,o,ms,src,dst,stop,[&](double rtf,double inDb,double outDb){QMetaObject::invokeMethod(&w,[&,rtf,inDb,outDb]{status->setText(QString("RTF %1 | In %2 dB | Out %3 dB").arg(rtf,0,'f',3).arg(inDb,0,'f',1).arg(outDb,0,'f',1));},Qt::QueuedConnection);});}catch(const std::exception& e){msg=QString::fromUtf8(e.what());}QMetaObject::invokeMethod(&w,[&,msg]{status->setText(msg);live->setText("Start microphone");live->setEnabled(true);run->setEnabled(true);},Qt::QueuedConnection);});worker->start();
 });
#endif
 QObject::connect(run,&QPushButton::clicked,&w,[&]{
 auto in=QFileDialog::getOpenFileName(&w,"Input float32 PCM");if(in.isEmpty())return;
 auto out=QFileDialog::getSaveFileName(&w,"Output float32 PCM","converted.raw");if(out.isEmpty()||out==in)return;
 joinWorker();run->setEnabled(false);
#ifdef VM_LIVE_AUDIO
 live->setEnabled(false);
#endif
 status->setText("Converting...");
 auto path=models->text().toStdString();int speaker=voices->currentIndex(),shift=std::clamp(pitch->value()+defaults[speaker],-12,12);
#ifdef _WIN32
 path=voices->currentData().toString().toStdString();speaker=-1;
#endif

 worker=QThread::create([&,path,speaker,shift,in,out]{QString msg;try{beatrice::Stream s(path,speaker);std::ifstream f(in.toStdString(),std::ios::binary);std::ofstream o(out.toStdString(),std::ios::binary);if(!f||!o)throw std::runtime_error("Cannot open PCM file");float x[160];size_t frames=0;auto t=std::chrono::steady_clock::now();while(f.read(reinterpret_cast<char*>(x),sizeof(x))){auto y=s.push(x,shift);o.write(reinterpret_cast<char*>(y.data()),y.size()*4);++frames;}if(!frames||!o)throw std::runtime_error("Empty input or write error");double rtf=std::chrono::duration<double>(std::chrono::steady_clock::now()-t).count()/(frames*.01);msg=QString("Done | RTF %1").arg(rtf,0,'f',3);}catch(const std::exception& e){msg=QString::fromUtf8(e.what());}QMetaObject::invokeMethod(&w,[&,msg]{status->setText(msg);run->setEnabled(true);
#ifdef VM_LIVE_AUDIO
 live->setEnabled(true);
#endif
},Qt::QueuedConnection);});worker->start();
 });
 if(voices->count()==0){run->setEnabled(false);
#ifdef VM_LIVE_AUDIO
 live->setEnabled(false);
#endif
 }w.show();int rc=app.exec();stop=true;joinWorker();return rc;
}
