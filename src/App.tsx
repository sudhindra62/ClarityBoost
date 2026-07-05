/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import { Play, Volume2, MoreVertical } from "lucide-react";

export default function App() {
  return (
    <div className="min-h-screen font-sans bg-gradient-to-br from-[#3b2b5f] via-[#a33b65] to-[#fca876] flex flex-col items-center p-6 md:p-12 overflow-x-hidden pt-16 md:pt-24">
      
      {/* Header */}
      <h1 className="text-white text-4xl md:text-[54px] font-semibold mb-12 md:mb-16 tracking-tight drop-shadow-sm">
        ClarityBoost
      </h1>

      {/* Main Grid */}
      <div className="w-full max-w-[1040px] grid grid-cols-1 md:grid-cols-2 gap-6 lg:gap-8">
        
        {/* Left Column: Photo Enhancement */}
        <div className="flex flex-col gap-9">
          {/* Main Card */}
          <div className="bg-gradient-to-b from-[#0275a5] to-[#019ab7] rounded-[24px] p-8 flex flex-col relative shadow-[0_20px_50px_rgba(0,0,0,0.25)] border-[0.5px] border-white/20 h-[480px]">
            <h2 className="text-white text-[28px] font-semibold mb-2">Photo Enhancement</h2>
            <p className="text-white/95 text-base mb-10 font-normal">Upload a photo to enhance its quality</p>
            
            {/* Visual Area */}
            <div className="flex-1 flex flex-col items-center justify-start">
              <div className="w-[180px] h-[230px] rounded-[18px] overflow-hidden shadow-[0_15px_40px_rgba(0,0,0,0.3)] border border-white/10 mb-6 relative">
                <img 
                  src="https://images.unsplash.com/photo-1518837695005-2083093ee35b?auto=format&fit=crop&q=80&w=600" 
                  alt="Ocean waves preview" 
                  className="w-full h-full object-cover"
                />
              </div>
              
              {/* Button */}
              <button className="mt-auto mb-1 bg-[#3a3c42] text-white rounded-[12px] px-14 py-[13px] font-medium shadow-lg hover:bg-[#2e3035] transition-colors border-[0.5px] border-[#5a5c62] text-[17px] w-max">
                Enhance
              </button>
            </div>
          </div>

          {/* Drag & Drop Zone */}
          <div className="bg-[#efa583]/90 rounded-[20px] p-8 text-center shadow-lg border border-white/10">
            <p className="text-[#461c0d] font-medium text-[17px] mx-auto max-w-[300px] leading-relaxed">
              Drag and drop your photo here or<br/>click to select a file
            </p>
          </div>
        </div>

        {/* Right Column: Video Enhancement */}
        <div className="flex flex-col gap-9">
          {/* Main Card */}
          <div className="bg-gradient-to-b from-[#ea535a] to-[#f78170] rounded-[24px] p-8 flex flex-col relative shadow-[0_20px_50px_rgba(0,0,0,0.25)] border-[0.5px] border-white/20 h-[480px]">
            <h2 className="text-white text-[28px] font-semibold mb-2">Video Enhancement</h2>
            <p className="text-white/95 text-base mb-10 font-normal">Upload a video to enhance its quality</p>
            
            {/* Visual Area */}
            <div className="flex-1 flex flex-col items-center justify-start mt-2">
              
              {/* Video Mockup */}
              <div className="w-full max-w-[320px] bg-[#363230] rounded-[20px] overflow-hidden shadow-[0_15px_40px_rgba(0,0,0,0.3)] border border-white/5 mb-8">
                {/* Empty Video Area */}
                <div className="w-full aspect-[16/8] bg-[#433e3b]"></div>
                
                {/* Controls */}
                <div className="bg-[#332e2c] px-5 py-3.5 flex items-center gap-4">
                  <Play className="text-white w-[18px] h-[18px] fill-white" />
                  <span className="text-white/90 text-sm font-medium">0:00</span>
                  
                  {/* Progress Bar */}
                  <div className="flex-1 h-[6px] bg-[#4a4542] rounded-full overflow-hidden">
                    <div className="w-1/3 h-full bg-[#7a7572]"></div>
                  </div>
                  
                  <Volume2 className="text-white w-5 h-5" />
                  <MoreVertical className="text-white w-5 h-5 ml-1" />
                </div>
              </div>
              
              {/* Button */}
              <button className="mt-auto mb-1 bg-[#3a3c42] text-white rounded-[12px] px-14 py-[13px] font-medium shadow-lg hover:bg-[#2e3035] transition-colors border-[0.5px] border-[#5a5c62] text-[17px] w-max">
                 Enhance
              </button>
            </div>
          </div>

          {/* Drag & Drop Zone */}
          <div className="bg-[#fca580]/90 rounded-[20px] p-8 text-center shadow-lg border border-white/10">
            <p className="text-[#461c0d] font-medium text-[17px] mx-auto max-w-[300px] leading-relaxed">
              Drag and drop your video here or<br/>click to select a file
            </p>
          </div>
        </div>

      </div>
    </div>
  );
}
